import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.io.File;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.Map;
import java.util.EnumMap;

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

    record Token(TokenType type, String value, int position){}


    private static void run_shell_command(String command) {
        try {
            ProcessBuilder pb = new ProcessBuilder(command.split(" "));
            pb.inheritIO();
            Process process = pb.start();
            int exitCode = process.waitFor();
            if (exitCode != 0) {
                System.err.println("Command failed with exit code: " + exitCode);
            }
        } catch (IOException e) {
            System.err.println("Failed to start command: " + e.getMessage());
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            System.err.println("Interrupted while waiting for command.");
        }
    }

    private static void tokenize(String inputFile) throws IOException {
        String source = Files.readString(Path.of(inputFile));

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
        int position = 0;

        while (position < source.length()) {
            char current = source.charAt(position);

            if (Character.isWhitespace(current)) {
                position++;
                continue;
            }
        //find best match, maximal munch
        TokenType bestType = null;
        String bestValue = "";

        for (Map.Entry<TokenType, Pattern> entry : patterns.entrySet()) {
            TokenType type = entry.getKey();
            Pattern pattern = entry.getValue();

            Matcher matcher = pattern.matcher(source);
            matcher.region(position, source.length());
            matcher.useTransparentBounds(true);

            if (matcher.lookingAt()) {
                String value = matcher.group();

                if (value.length() > bestValue.length()) {
                    bestType = type;
                    bestValue = value;
                }
            }
        }
        if (bestType == null) {
            throw new IllegalArgumentException("Unrecognized token at position " + position);
        }

        System.out.println("Token: " + bestType + " Value: " + bestValue);
        position += bestValue.length();
        }
    }
    public static void main(String[] args) {
        if (args.length < 1) {
            System.out.println("Please provide a file path as an argument.");
            return;
        }

        String inputFile = args[0];

        System.out.println("Got file path: " + inputFile);
        String preprocessedFile = "preprocessed.c";
        String outputFile = "output";

        run_shell_command("gcc -E -P " + inputFile + " -o " + preprocessedFile);


        //TODO implement an entire C compiler for this step
        try {
            tokenize(preprocessedFile);
        } catch (IOException e) {
            System.err.println("Error reading source file: " + e.getMessage());
            System.exit(1);
        }

        File myFile = new File(preprocessedFile);
        if (myFile.delete()) {
            System.out.println("Deleted the file: " + myFile.getName());
        } else {
            System.out.println("Failed to delete the file.");
        }

        run_shell_command("gcc " + preprocessedFile + " -o " + outputFile);

    }
}
