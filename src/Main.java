import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.*;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

public class Main {

    static final String BASE = "KGS";
    static final Map<String, Double> RATES = Map.of("KGS", 1.0, "USD", 87.0, "EUR", 95.0, "RUB", 1.1);
    static final Map<String, String> CURRENCIES = new HashMap<>();
    static final Set<String> INCOME = Set.of("received", "salary", "bonus", "income", "earned", "refund", "cashback", "+");
    static final Set<String> EXPENSE = Set.of("paid", "spent", "bought", "purchase", "expense", "bill", "fee", "-");
    static final Set<String> VERBS = Set.of("received", "earned", "paid", "spent", "bought");
    static final Set<String> FILLERS = Set.of("for", "from", "on", "to", "at", "of", "the", "a", "-");
    static final Pattern AMOUNT = Pattern.compile("^([+-]?)(\\D*?)([+-]?)(\\d[\\d.,]*)(\\D*)$");

    static {
        for (String s : new String[]{"$", "usd", "dollar"}) CURRENCIES.put(s, "USD");
        for (String s : new String[]{"€", "eur", "euro"}) CURRENCIES.put(s, "EUR");
        for (String s : new String[]{"₽", "rub", "руб"}) CURRENCIES.put(s, "RUB");
        for (String s : new String[]{"с", "с.", "сом", "som", "kgs"}) CURRENCIES.put(s, "KGS");
    }

    static class Transaction {
        String type = "UNKNOWN", currency, note;
        Double amount, base;
        List<String> warnings = new ArrayList<>();
    }

    public static void main(String[] args) throws Exception {
        String input = args.length > 0 ? args[0] : "input.txt";
        String output = args.length > 1 ? args[1] : "output.txt";
        List<String> lines = Files.readAllLines(Path.of(input), StandardCharsets.UTF_8);
        String report = buildReport(parseAll(lines));
        Files.writeString(Path.of(output), report, StandardCharsets.UTF_8);
        System.out.println(report);
    }

    static List<Transaction> parseAll(List<String> lines) {
        List<Pattern> templates = new ArrayList<>();
        List<Transaction> result = new ArrayList<>();
        for (String raw : lines) {
            String line = raw.trim();
            if (line.toUpperCase().startsWith("#TEMPLATE:")) {
                templates.add(compileTemplate(line.substring(10)));
            } else if (!line.isEmpty() && !line.startsWith("#")) {
                result.add(parseLine(line, templates));
            }
        }
        return result;
    }

    static Transaction parseLine(String line, List<Pattern> templates) {
        for (Pattern p : templates) {
            Matcher m = p.matcher(line);
            if (m.matches()) return fromTemplate(m);
        }
        return fromText(line);
    }

    static Pattern compileTemplate(String template) {
        Map<String, String> groups = Map.of(
                "TYPE", "(?<type>\\S+)",
                "AMOUNT", "(?<amount>[+-]?\\d[\\d.,]*)",
                "CURRENCY", "(?<currency>[^\\s\\d]+)",
                "NOTE", "(?<note>.*?)");
        StringBuilder regex = new StringBuilder("(?iu)^");
        Matcher m = Pattern.compile("\\[(TYPE|AMOUNT|CURRENCY|NOTE)\\]").matcher(template);
        int last = 0;
        while (m.find()) {
            regex.append(literal(template.substring(last, m.start()))).append(groups.get(m.group(1)));
            last = m.end();
        }
        return Pattern.compile(regex.append(literal(template.substring(last))).append("$").toString());
    }

    static String literal(String text) {
        text = text.trim();
        return text.isEmpty() ? "\\s*" : "\\s*" + Pattern.quote(text) + "\\s*";
    }

    static String group(Matcher m, String name) {
        try {
            return m.group(name);
        } catch (IllegalArgumentException e) {
            return null;
        }
    }

    static Transaction fromTemplate(Matcher m) {
        Transaction t = new Transaction();
        String amount = group(m, "amount"), currency = group(m, "currency"), type = group(m, "type");
        if (amount != null) readAmount(t, amount);
        if (currency != null) t.currency = detectCurrency(currency);
        if (type != null && !classify(List.of(type)).equals("UNKNOWN")) t.type = classify(List.of(type));
        t.note = group(m, "note");
        return finish(t);
    }

    static Transaction fromText(String line) {
        Transaction t = new Transaction();
        List<String> words = new ArrayList<>(Arrays.asList(line.split("\\s+")));
        int i = findAmount(words);
        if (i >= 0) readAmount(t, words.remove(i));
        if (t.currency == null) t.currency = takeCurrency(words, i);
        if (t.type.equals("UNKNOWN")) t.type = classify(words);
        t.note = buildNote(words);
        return finish(t);
    }

    static int findAmount(List<String> words) {
        for (int i = 0; i < words.size(); i++) {
            Matcher m = AMOUNT.matcher(words.get(i));
            if (m.matches() && isAffix(m.group(2)) && isAffix(m.group(5))) return i;
        }
        return -1;
    }

    static boolean isAffix(String s) {
        return s.isEmpty() || detectCurrency(s) != null || s.matches("[.,;:!]+");
    }

    static void readAmount(Transaction t, String word) {
        Matcher m = AMOUNT.matcher(word);
        if (!m.matches()) {
            t.warnings.add("Invalid amount '" + word + "'");
            return;
        }
        String sign = m.group(1) + m.group(3);
        if (sign.contains("+")) t.type = "INCOME";
        if (sign.contains("-")) t.type = "EXPENSE";
        t.amount = parseNumber(m.group(4).replaceAll("[.,]+$", ""));
        if (t.amount == null) t.warnings.add("Invalid amount '" + word + "'");
        String cur = detectCurrency(m.group(2));
        t.currency = cur != null ? cur : detectCurrency(m.group(5));
    }

    static Double parseNumber(String s) {
        if (s.matches("\\d{1,3}(,\\d{3})+(\\.\\d+)?")) return Double.parseDouble(s.replace(",", ""));
        if (s.matches("\\d+([.,]\\d+)?")) return Double.parseDouble(s.replace(",", "."));
        return null;
    }

    static String detectCurrency(String s) {
        if (s == null || s.isEmpty()) return null;
        String key = s.toLowerCase();
        return CURRENCIES.getOrDefault(key, CURRENCIES.get(key.replaceAll("[.,;:!]+$", "")));
    }

    static String takeCurrency(List<String> words, int near) {
        List<Integer> order = new ArrayList<>(List.of(near, near - 1));
        for (int i = 0; i < words.size(); i++) order.add(i);
        for (int i : order) {
            if (i < 0 || i >= words.size()) continue;
            boolean neighbour = i == near || i == near - 1;
            if (!neighbour && words.get(i).equalsIgnoreCase("с")) continue;
            String code = detectCurrency(words.get(i));
            if (code != null) {
                words.remove(i);
                return code;
            }
        }
        return null;
    }

    static String classify(List<String> words) {
        boolean income = false, expense = false;
        for (String w : words) {
            income |= INCOME.contains(clean(w));
            expense |= EXPENSE.contains(clean(w));
        }
        if (income == expense) return "UNKNOWN";
        return income ? "INCOME" : "EXPENSE";
    }

    static String clean(String word) {
        return word.toLowerCase().replaceAll("[^\\p{L}+-]", "");
    }

    static String buildNote(List<String> words) {
        List<String> note = new ArrayList<>();
        for (String w : words) if (!VERBS.contains(clean(w))) note.add(w);
        while (!note.isEmpty() && FILLERS.contains(clean(note.get(0)))) note.remove(0);
        while (!note.isEmpty() && FILLERS.contains(clean(note.get(note.size() - 1)))) note.remove(note.size() - 1);
        return String.join(" ", note).replaceAll("[.,;:!]+$", "");
    }

    static Transaction finish(Transaction t) {
        if (t.note == null || t.note.isEmpty()) t.note = "Uncategorized";
        List<String> missing = new ArrayList<>();
        if (t.amount == null && t.warnings.isEmpty()) missing.add("amount");
        if (t.currency == null) missing.add("currency");
        if (t.type.equals("UNKNOWN")) missing.add("type");
        if (!missing.isEmpty()) {
            String last = missing.remove(missing.size() - 1);
            t.warnings.add("Missing " + (missing.isEmpty() ? last : String.join(", ", missing) + " & " + last));
        }
        if (t.amount != null && t.currency != null) t.base = t.amount * RATES.get(t.currency);
        return t;
    }

    static String buildReport(List<Transaction> list) {
        StringBuilder sb = new StringBuilder("=== PARSED TRANSACTIONS ===\n");
        if (list.isEmpty()) sb.append("(no transactions found)\n");
        for (int i = 0; i < list.size(); i++) sb.append(formatLine(i + 1, list.get(i))).append("\n");
        double income = total(list, "INCOME"), outcome = total(list, "EXPENSE");
        long flagged = list.stream().filter(t -> !t.warnings.isEmpty()).count();
        sb.append("\n=== FINANCIAL SUMMARY (Base: ").append(BASE).append(") ===\n");
        sb.append(String.format("%-15s%11s %s%n", "Total Income:", money(income), BASE));
        sb.append(String.format("%-15s%11s %s%n", "Total Outcome:", money(outcome), BASE));
        sb.append(String.format(Locale.US, "%-15s%+,11.2f %s%n", "Net Balance:", income - outcome, BASE));
        sb.append("Skipped/Flagged Entries: ").append(flagged).append("\n");
        return sb.toString();
    }

    static String formatLine(int n, Transaction t) {
        String amount = t.amount == null ? String.format("%7s", "N/A") : String.format(Locale.US, "%7.2f", t.amount);
        String base = t.base == null ? String.format("%11s  ", "INVALID") : String.format("%10s %s", money(t.base), BASE);
        String note = t.warnings.isEmpty() ? t.note : t.note + " [Warning: " + String.join("; ", t.warnings) + "]";
        return String.format("%d. %-9s | Amount: %s %s (%s) | Note: %s",
                n, "[" + t.type + "]", amount, t.currency == null ? "???" : t.currency, base, note);
    }

    static double total(List<Transaction> list, String type) {
        double sum = 0;
        for (Transaction t : list) if (t.warnings.isEmpty() && t.type.equals(type)) sum += t.base;
        return sum;
    }

    static String money(double value) {
        return String.format(Locale.US, "%,.2f", value);
    }
}
