final class Checks {
    private Checks() {}
    static String required(String value, String field) {
        if (value == null || value.trim().isEmpty()) throw new IllegalArgumentException(field + " cannot be blank.");
        return value.trim();
    }
}
