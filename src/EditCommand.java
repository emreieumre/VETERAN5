import java.util.Objects;
/** An edit replaces a record, preserving its identifier. Enrollment keys are pairs. */
public record EditCommand(Kind kind, Action action, String id, String secondId, String value, boolean cascade) {
    public enum Kind { STUDENT, COURSE, CLASSROOM, ENROLLMENT, EXAM }
    public enum Action { ADD, UPDATE, DELETE }
    public EditCommand { Objects.requireNonNull(kind); Objects.requireNonNull(action); id = Checks.required(id, "ID"); }
}
