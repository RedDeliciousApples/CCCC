public class Main {
    public static void main(String[] args) {
        if (args.length < 1) {
            System.out.println("Please provide a file path as an argument.");
            return;
        }
        System.out.println("Got file path: " + args[0]);
    }
}
