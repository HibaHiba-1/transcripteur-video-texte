
package ma.ensa.transcripteur;

public class Main {

    public static void main(String[] args) {

        ImportQueue queue = new ImportQueue();

        // Task 1: Invalid YouTube URL
        queue.addTask(
            "https://www.youtube.com/watch?v=INVALID_TEST_ID"
        );

        // Task 2: Valid local video
        queue.addTask(
            "C:/Users/HP EliteBook Dragon/Downloads/sample-5s.mp4"
        );

        System.out.println("\nStarting error handling test...");

        queue.processAll();

        System.out.println("\nError handling test finished.");
        System.out.println("Remaining tasks: " + queue.size());
    }
}
