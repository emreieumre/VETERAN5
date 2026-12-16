import java.time.*;
import java.util.Objects;

public record TimeSlot(String slotId, LocalDate date, LocalTime start, LocalTime end) {
    public TimeSlot {
        slotId = Checks.required(slotId, "slotId");
        Objects.requireNonNull(date); Objects.requireNonNull(start); Objects.requireNonNull(end);
        if (!start.isBefore(end)) throw new IllegalArgumentException("Slot start must be before end.");
    }
    public boolean overlaps(TimeSlot other) {
        return date.equals(other.date) && start.isBefore(other.end) && other.start.isBefore(end);
    }
    @Override public String toString() { return date + " " + start + " - " + end; }
}
