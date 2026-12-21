import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

public class TestRunner {

    public static void main(String[] args) throws Exception {
        String dir = args.length > 0 ? args[0] : "tests";
        int passed = 0, total = 0;
        for (int i = 1; i <= 99; i++) {
            String id = String.format("%02d", i);
            Path input = Path.of(dir, "input_" + id + ".txt");
            Path expected = Path.of(dir, "output_" + id + ".txt");
            if (!Files.exists(input) || !Files.exists(expected)) continue;
            total++;
            String actual = Main.buildReport(Main.parseAll(Files.readAllLines(input, StandardCharsets.UTF_8)));
            String wanted = Files.readString(expected, StandardCharsets.UTF_8);
            if (normalize(actual).equals(normalize(wanted))) {
                passed++;
                System.out.println("Test " + id + ": PASS");
            } else {
                System.out.println("Test " + id + ": FAIL");
            }
        }
        System.out.println("\nPassed " + passed + " of " + total + " tests");
    }

    static String normalize(String s) {
        return s.replace("\r\n", "\n").trim();
    }
}
