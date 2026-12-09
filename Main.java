import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

public class Main {
    enum TokenType {
        INT,
        VOID,
        RETURN,
        IDENTIFIER,
        CONSTANT,
        OPEN_PAREN,
        CLOSE_PAREN,
        OPEN_BRACE,
        CLOSE_BRACE,
        SEMICOLON,
        TILDE,
        HYPHEN,
        DOUBLE_HYPHEN
    }

    enum Mode {LEX, PARSE, TACKY, COMPILE}

    private static final EnumMap<TokenType, Pattern> TOKEN_PATTERNS = createTokenPatterns();

    private static EnumMap<TokenType, Pattern> createTokenPatterns() {
        EnumMap<TokenType, Pattern> patterns = new EnumMap<>(TokenType.class);
        patterns.put(TokenType.INT, Pattern.compile("int\\b"));
        patterns.put(TokenType.VOID, Pattern.compile("void\\b"));
        patterns.put(TokenType.RETURN, Pattern.compile("return\\b"));
        patterns.put(TokenType.IDENTIFIER, Pattern.compile("[a-zA-Z_][a-zA-Z_0-9]*"));
        patterns.put(TokenType.CONSTANT, Pattern.compile("[0-9]+"));
        patterns.put(TokenType.OPEN_PAREN, Pattern.compile("\\("));
        patterns.put(TokenType.CLOSE_PAREN, Pattern.compile("\\)"));
        patterns.put(TokenType.OPEN_BRACE, Pattern.compile("\\{"));
        patterns.put(TokenType.CLOSE_BRACE, Pattern.compile("\\}"));
        patterns.put(TokenType.SEMICOLON, Pattern.compile(";"));
        patterns.put(TokenType.TILDE, Pattern.compile("~"));
        patterns.put(TokenType.HYPHEN, Pattern.compile("-"));
        patterns.put(TokenType.DOUBLE_HYPHEN, Pattern.compile("--"));
        return patterns;
    }

    private static int runCommand(String... command) throws IOException, InterruptedException {
        Process process = new ProcessBuilder(command).inheritIO().start();
        return process.waitFor();
    }

    private record Token(TokenType type, String value, int position) {}

    private record Invocation(Mode mode, Path inputFile) {}

    private static List<Token> tokenize(Path inputFile) throws IOException {
        String source = Files.readString(inputFile);
        List<Token> tokens = new ArrayList<>();
        int position = 0;

        while (position < source.length()) {
            if (Character.isWhitespace(source.charAt(position))) {
                position++;
                continue;
            }
            //reject things like 1foo, 2bar...
            if (Character.isDigit(source.charAt(position))) {
                int end = position + 1;
                while (end < source.length()
                        && Character.isLetterOrDigit(source.charAt(end))) {
                    end++;
                }
                if (end > position + 1
                        && (Character.isLetter(source.charAt(position + 1))
                        || source.charAt(position + 1) == '_')) {
                    throw new IllegalArgumentException(
                            "Identifier cannot start with a digit at position " + position);
                }
            }
            //maximal munch algorithm
            TokenType bestType = null;
            String bestValue = "";
            for (Map.Entry<TokenType, Pattern> entry : TOKEN_PATTERNS.entrySet()) {
                Matcher matcher = entry.getValue().matcher(source);
                matcher.region(position, source.length());
                if (matcher.lookingAt() && matcher.group().length() > bestValue.length()) {
                    bestType = entry.getKey();
                    bestValue = matcher.group();
                }
            }

            if (bestType == null) {
                throw new IllegalArgumentException(
                        "Unrecognized token at position " + position);
            }
            tokens.add(new Token(bestType, bestValue, position));
            position += bestValue.length();
        }
        return tokens;
    }

    private static Invocation parseInvocation(String[] args) {
        if (args.length == 1) {
            return new Invocation(Mode.COMPILE, Path.of(args[0]));
        }
        if (args.length == 2) {
            Mode mode = switch (args[0]) {
                case "--lex" -> Mode.LEX;
                case "--parse" -> Mode.PARSE;
                case "--tacky" -> Mode.TACKY;
                default -> null;
            };
            if (mode != null) {
                return new Invocation(mode, Path.of(args[1]));
            }
        }
        throw new IllegalArgumentException("Usage: mycc [--lex|--parse] input.c");
    }

    public static void main(String[] args) {
        System.exit(run(args));
    }

    private static int run(String[] args) {
        Mode mode;
        Path inputFile;
        try {
            Invocation invocation = parseInvocation(args);
            mode = invocation.mode();
            inputFile = invocation.inputFile().toAbsolutePath().normalize();
        } catch (IllegalArgumentException e) {
            System.err.println(e.getMessage());
            return 2;
        }

        if (!Files.isRegularFile(inputFile)) {
            System.err.println("Input file does not exist: " + inputFile);
            return 2;
        }

        Path preprocessedFile = inputFile.resolveSibling(inputFile.getFileName() + ".i");
        try {
            int preprocessStatus = runCommand(
                    "gcc", "-E", "-P", inputFile.toString(), "-o", preprocessedFile.toString());
            if (preprocessStatus != 0) {
                System.err.println("Preprocessing failed with exit code " + preprocessStatus);
                return preprocessStatus;
            }

            List<Token> tokens = tokenize(preprocessedFile);
            switch (mode) {
                case LEX -> tokens.forEach(token -> System.out.println(token.type() + " " + token.value()));
                case PARSE -> System.out.println(Parser.render(new Parser(tokens).parse(), 0));
                case TACKY -> new TackyGenerator().generate(new Parser(tokens).parse()).function().body().forEach(System.out::println);
                case COMPILE -> {
                    Ast.Program ast = new Parser(tokens).parse();
                    Path assemblyFile = inputFile.resolveSibling(
                            inputFile.getFileName().toString().replaceFirst("\\.[^.]+$", "")
                                    + ".s");
                    Files.writeString(assemblyFile, Codegen.generate(ast));
                    Path executableFile = inputFile.resolveSibling(
                            inputFile.getFileName().toString().replaceFirst("\\.[^.]+$", ""));
                    int linkStatus = runCommand(
                            "gcc", assemblyFile.toString(), "-o", executableFile.toString());
                    if (linkStatus != 0) {
                        System.err.println("Linking failed with exit code " + linkStatus);
                        return linkStatus;
                    }
                }
            }
            return 0;
        } catch (IOException e) {
            System.err.println("Compiler driver error: " + e.getMessage());
            return 1;
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            System.err.println("Compiler driver interrupted.");
            return 1;
        } catch (SyntaxError e) {
            System.err.println("Syntax error: " + e.getMessage());
            return 1;
        } catch (IllegalArgumentException e) {
            System.err.println("Lexical error: " + e.getMessage());
            return 1;
        } finally {
            try {
                Files.deleteIfExists(preprocessedFile);
            } catch (IOException e) {
                System.err.println("Could not delete " + preprocessedFile + ": " + e.getMessage());
            }
        }
    }

    private static final class Parser {
        private final List<Token> tokens;
        private int position;

        Parser(List<Token> tokens) {
            this.tokens = tokens;
            this.position = 0;
        }

        // <program> ::= <function>
        Ast.Program parse() {
            Ast.Program program = new Ast.Program(parseFunctionDefinition());
            if (position != tokens.size()) {
                Token extra = tokens.get(position);
                throw new SyntaxError("unexpected " + extra.type() + " '" + extra.value()
                        + "' at position " + extra.position() + " after end of program");
            }
            return program;
        }

        // <function> ::= "int" <identifier> "(" "void" ")" "{" <statement> "}"
        private Ast.FunctionDefinition parseFunctionDefinition() {
            expect(TokenType.INT);
            String name = expect(TokenType.IDENTIFIER).value();
            expect(TokenType.OPEN_PAREN);
            expect(TokenType.VOID);
            expect(TokenType.CLOSE_PAREN);
            expect(TokenType.OPEN_BRACE);
            Ast.Statement body = parseStatement();
            expect(TokenType.CLOSE_BRACE);
            return new Ast.FunctionDefinition(name, body);
        }

        // <statement> ::= "return" <exp> ";"
        private Ast.Statement parseStatement() {
            expect(TokenType.RETURN);
            Ast.Exp value = parseExp();
            expect(TokenType.SEMICOLON);
            return new Ast.Return(value);
        }

        // <exp> ::= <int> | <unop> <exp> | "(" <exp> ")"
        private Ast.Exp parseExp() {
            Token token = peek();
            if (token.type() == TokenType.HYPHEN || token.type() == TokenType.TILDE) {
                return parseUnop();
            } else if (token.type() == TokenType.OPEN_PAREN) {
                expect(TokenType.OPEN_PAREN);
                Ast.Exp exp = parseExp();
                expect(TokenType.CLOSE_PAREN);
                return exp;
            }  else if (token.type() == TokenType.CONSTANT) {
                return parseConstant();
            } else {
                throw new SyntaxError("expected expression but found " + token.type()
                        + " '" + token.value() + "' at position " + token.position());
            }
        }

        private Ast.Exp parseConstant() {
            Token token = expect(TokenType.CONSTANT);
            try {
                return new Ast.Constant(Integer.parseInt(token.value()));
            } catch (NumberFormatException e) {
                throw new SyntaxError("integer constant out of range: " + token.value()
                        + " at position " + token.position());
            }
        }

        //<unop> ::= "-" | "~"
        private Ast.Exp parseUnop() {
            Token token = peek();
            if (token.type() == TokenType.HYPHEN) {
                expect(TokenType.HYPHEN);
                return new Ast.Negate(parseExp());
            } else if (token.type() == TokenType.TILDE) {
                expect(TokenType.TILDE);
                return new Ast.Complement(parseExp());
            } else {
                throw new SyntaxError("expected unary operator but found " + token.type()
                        + " '" + token.value() + "' at position " + token.position());
            }
        }

        private static String render(Ast node, int depth) {
            String pad = "    ".repeat(depth + 1);
            return switch (node) {
                case Ast.Program p ->
                        "Program(\n" + pad + render(p.function(), depth + 1) + ")";
                case Ast.FunctionDefinition f ->
                        "Function(\n"
                        + pad + "name=\"" + f.name() + "\",\n"
                        + pad + "body=" + render(f.body(), depth + 1) + ")";
                case Ast.Return r ->
                        "Return(\n" + pad + render(r.exp(), depth + 1) + ")";
                case Ast.Constant c ->
                        "Constant(" + c.value() + ")";
                case Ast.Complement c ->
                        "Complement(\n" + pad + render(c.exp(), depth + 1) + ")";
                case Ast.Negate n ->
                        "Negate(\n" + pad + render(n.exp(), depth + 1) + ")";
            };
        }

        private Token expect(TokenType expectedType) {
            if (position >= tokens.size()) {
                throw new SyntaxError("unexpected end of input, expected " + expectedType);
            }
            Token actual = tokens.get(position);
            if (actual.type() != expectedType) {
                throw new SyntaxError("expected " + expectedType + " but found " + actual.type()
                        + " '" + actual.value() + "' at position " + actual.position());
            }
            position++;
            return actual;
        }

        private Token peek() {
            if (position >= tokens.size()) {
                throw new SyntaxError("unexpected end of input");
            }
            return tokens.get(position);
        }
    }

    private static final class SyntaxError extends RuntimeException {
        SyntaxError(String message) {
            super(message);
        }
    }

    private static final class AstToAssemblyAstConverter {
        /* conversions:

        Program(function_definition) becomes Program(function_definition)

        Function(name, body) becomes Function(name, instructions)

        Return(exp) becomes Mov(exp, Register) Ret

        Constant(int) becomes Imm(int) */
        public static AssemblyAst convert(Ast node) {
            return switch (node) {
                case Ast.Program p -> new AssemblyAst.Program((AssemblyAst.FunctionDefinition) convert(p.function()));
                case Ast.FunctionDefinition f -> new AssemblyAst.FunctionDefinition(
                        f.name(), convertInstructions(f.body()));
                case Ast.Return r -> new AssemblyAst.Mov(
                        (AssemblyAst.Operand) convert(r.exp()),
                        new AssemblyAst.Register("eax"));
                case Ast.Constant c -> new AssemblyAst.Imm(c.value());
                // TODO: needs somewhere to hold intermediate values
                case Ast.Unary u -> throw new UnsupportedOperationException(
                        "code generation for unary operators is not implemented yet");
            };
        }

        private static List<AssemblyAst.Instruction> convertInstructions(Ast.Statement statement) {
            return switch (statement) {
                case Ast.Return r -> List.of(
                        (AssemblyAst.Instruction) convert(r),
                        new AssemblyAst.Ret());
            };
        }
    }

    private static final class Codegen {
        public static String generate(Ast ast) {
            AssemblyAst.Program program = (AssemblyAst.Program) AstToAssemblyAstConverter.convert(ast);
            AssemblyAst.FunctionDefinition function = program.function();
            StringBuilder output = new StringBuilder();
            output.append("\t.text\n")
                    .append("\t.globl ").append(function.name()).append('\n')
                    .append("\t.type ").append(function.name()).append(", @function\n")
                    .append(function.name()).append(":\n");

            for (AssemblyAst.Instruction instruction : function.instructions()) {
                output.append(renderInstruction(instruction)).append('\n');
            }
            output.append("\t.size ").append(function.name()).append(", .-")
                    .append(function.name()).append('\n')
                    .append("\t.section .note.GNU-stack,\"\",@progbits\n");
            return output.toString();
        }

        private static String renderInstruction(AssemblyAst.Instruction instruction) {
            return switch (instruction) {
                case AssemblyAst.Mov mov -> "\tmovl\t" + renderOperand(mov.src())
                        + ", " + renderOperand(mov.dest());
                case AssemblyAst.Ret ret -> "\tret";
            };
        }

        private static String renderOperand(AssemblyAst.Operand operand) {
            return switch (operand) {
                case AssemblyAst.Imm imm -> "$" + imm.value();
                case AssemblyAst.Register register -> "%" + register.name();
            };
        }
    }
}