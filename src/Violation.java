public record Violation(String rule, String message) {
    @Override public String toString() { return rule + ": " + message; }
}

