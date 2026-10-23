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
        List<Token> tokens = new java.util.ArrayList<>();s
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
            return Path.of(args[1]);
        }
        throw new IllegalArgumentException("Usage: mycc [--lex] input.c");
    }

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

            tokenize(preprocessedFile);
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
}
