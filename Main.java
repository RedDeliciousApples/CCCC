import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.EnumMap;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.List;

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
        SEMICOLON
    }

    enum Mode {LEX, PARSE, COMPILE}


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
        return patterns;
    }

    private static int runCommand(String... command) throws IOException, InterruptedException {
        Process process = new ProcessBuilder(command).inheritIO().start();
        return process.waitFor();
    }

    private record Token(TokenType type, String value, int position) {}

    private static List<Token> tokenize(Path inputFile) throws IOException {
        String source = Files.readString(inputFile);
        List<Token> tokens = new java.util.ArrayList<>();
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

    private static Path parseInputPath(String[] args) {
        if (args.length == 1) {
            return Path.of(args[0]);
        }
        if (args.length == 2 && args[0].equals("--lex")) {
            mode = Mode.LEX;
            return Path.of(args[1]);
        }
        if (args.length == 2 && args[0].equals("--parse")) { 
            mode = Mode.PARSE;
            return Path.of(args[1]);
        }
        throw new IllegalArgumentException("Usage: mycc [--lex] input.c");
    }
    private static Mode mode = Mode.COMPILE;
    public static void main(String[] args) {
        Path inputFile;
        try {
            inputFile = parseInputPath(args).toAbsolutePath().normalize();
        } catch (IllegalArgumentException e) {
            System.err.println(e.getMessage());
            System.exit(2);
            return;
        }

        if (!Files.isRegularFile(inputFile)) {
            System.err.println("Input file does not exist: " + inputFile);
            System.exit(2);
            return;
        }

        Path preprocessedFile = inputFile.resolveSibling(inputFile.getFileName() + ".i");
        try {
            int preprocessStatus = runCommand(
                    "gcc", "-E", "-P", inputFile.toString(), "-o", preprocessedFile.toString());
            if (preprocessStatus != 0) {
                System.exit(preprocessStatus);
                return;
            }

            List <Token> tokens = tokenize(preprocessedFile);
            switch (mode){
                case LEX -> tokens.forEach(token -> System.out.println(token.type() + " " + token.value()));
                case PARSE -> System.out.println(Parser.render(new Parser(tokens).parse(), 0));
                case COMPILE -> new Parser(tokens).parse(); // for now, placehodler
            }
        } catch (IOException e) {
            System.err.println("Compiler driver error: " + e.getMessage());
            System.exit(1);
            return;
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            System.err.println("Compiler driver interrupted.");
            System.exit(1);
            return;
        } catch (IllegalArgumentException e) {
            System.err.println("Lexical error: " + e.getMessage());
            System.exit(1);
            return;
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

        Ast.Program parse() {
            Ast.Program program = new Ast.Program(parseFunctionDefinition());

            if (position != tokens.size()) {
                throw new IllegalArgumentException("Unexpected token at position " + position);
            }
            return program;
        }

        private Ast.FunctionDefinition parseFunctionDefinition() {
            expect(TokenType.INT);
            Token name = expect(TokenType.IDENTIFIER);
            expect(TokenType.OPEN_PAREN);
            expect(TokenType.VOID);
            expect(TokenType.CLOSE_PAREN);
            expect(TokenType.OPEN_BRACE);
            expect(TokenType.RETURN);
            Token value = expect(TokenType.CONSTANT);
            expect(TokenType.SEMICOLON);
            expect(TokenType.CLOSE_BRACE);
            return new Ast.FunctionDefinition(
                    name.value(), new Ast.Return(new Ast.Constant(Integer.parseInt(value.value()))));
        }

        private Ast.Statement parseStatement() {
            Token token = tokens.get(position);
            if (token.type() == TokenType.RETURN) {
                position++;
                return new Ast.Return(parseExp());
            }
            throw new IllegalArgumentException("Unexpected token at position " + position);
        }

        private Ast.Exp parseExp() {
            Token token = tokens.get(position);
            if (token.type() == TokenType.CONSTANT) {
                position++;
                return new Ast.Constant(Integer.parseInt(token.value()));
            }
            throw new IllegalArgumentException("Unexpected token at position " + position);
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
            };
    }

        private Token expect(TokenType expectedType) {
            if (position >= tokens.size() || tokens.get(position).type() != expectedType) {
                throw new IllegalArgumentException("Expected " + expectedType + " at position " + position);
            }
            return tokens.get(position++);
        }
    }
}