import java.time.LocalDate;
/** Null or blank identifiers and a null date mean no filter. */
public record ScheduleQuery(String studentId, String courseId, String roomId, LocalDate date) {
    public static ScheduleQuery all() { return new ScheduleQuery(null, null, null, null); }
    static boolean matches(String filter, String value) { return filter == null || filter.isBlank() || filter.equals(value); }
}
