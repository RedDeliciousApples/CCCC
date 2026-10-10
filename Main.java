import java.io.IOException;
import java.io.File;

public class Main {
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
        File myFile = new File(preprocessedFile);
        if (myFile.delete()) {
            System.out.println("Deleted the file: " + myFile.getName());
        } else {
            System.out.println("Failed to delete the file.");
        }

        run_shell_command("gcc " + preprocessedFile + " -o " + outputFile);

    }
}
