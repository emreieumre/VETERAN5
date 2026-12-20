import java.time.*;
import java.util.*;

public final class PlanningConfig {

    public record Counts(Integer days, Integer rooms, Integer courses, Integer students) {}
    private final List<LocalDate> dates;
    private final List<TimeSlot> slots;
    private final Counts expectedCounts;
    private final Map<String, TimeSlot> byId;
    public PlanningConfig(List<LocalDate> dates, List<TimeSlot> slots, Counts expectedCounts) {
        this.dates = List.copyOf(dates); this.slots = List.copyOf(slots);
        this.expectedCounts = Objects.requireNonNull(expectedCounts);
        Map<String, TimeSlot> index = new HashMap<>(); for (TimeSlot s : slots) index.put(s.slotId(), s); byId = Map.copyOf(index);
    }
    public static final int MAX_DAYS = 365;
    private static final LocalDate INTERNAL_START = LocalDate.of(2000, 1, 1);
    
    public static PlanningConfig forDays(int dayCount, DatasetSnapshot data) {
        if (dayCount < 1 || dayCount > MAX_DAYS)
            throw new IllegalArgumentException("Number of days must be between 1 and " + MAX_DAYS + ".");
        List<LocalDate> dates = new ArrayList<>();
        List<TimeSlot> slots = new ArrayList<>();
        int[] hours = {9, 11, 13, 15};
        for (int d = 0; d < dayCount; d++) {
            LocalDate date = INTERNAL_START.plusDays(d);
            dates.add(date);
            for (int i = 0; i < hours.length; i++)
                slots.add(new TimeSlot("D" + (d+1) + "S" + (i+1), date,
                        LocalTime.of(hours[i],0), LocalTime.of(hours[i]+1,0)));
        }
        return new PlanningConfig(dates, slots, new Counts(dayCount, data.rooms().size(),
                data.courses().size(), data.students().size()));
    }
    public int dayNumber(LocalDate date) {
        int i = dates.stream().sorted().toList().indexOf(date);
        if (i < 0) throw new IllegalArgumentException("Date outside planning period.");
        return i + 1;
    }
    public List<LocalDate> dates() { return dates; }
    public List<TimeSlot> slots() { return slots; }
    public Counts expectedCounts() { return expectedCounts; }
    public TimeSlot slot(String id) { return byId.get(id); }
    public List<String> validate() {
        List<String> errors = new ArrayList<>();
        Set<LocalDate> unique = new HashSet<>(dates);
        if (dates.isEmpty() || unique.size() != dates.size()) errors.add("Planning dates must be nonempty and unique.");
        if (slots.isEmpty()) errors.add("At least one slot is required.");
        if (byId.size() != slots.size()) errors.add("Slot IDs must be unique.");
        for (TimeSlot s : slots) if (!unique.contains(s.date())) errors.add("Slot outside planning dates: " + s.slotId());
        List<TimeSlot> sorted = slots.stream().sorted(Comparator.comparing(TimeSlot::date).thenComparing(TimeSlot::start)).toList();
        for (int i = 1; i < sorted.size(); i++) if (sorted.get(i-1).overlaps(sorted.get(i))) errors.add("Overlapping configured slots: " + sorted.get(i-1).slotId() + ", " + sorted.get(i).slotId());
        checkCount(errors, "days", expectedCounts.days(), dates.size());
        for (Integer n : new Integer[]{expectedCounts.rooms(), expectedCounts.courses(), expectedCounts.students()}) if (n != null && n < 0) errors.add("Expected counts cannot be negative.");
        return errors;
    }
    public List<String> validate(DatasetSnapshot data) {
        List<String> errors = validate(); errors.addAll(data.validate());
        checkCount(errors, "rooms", expectedCounts.rooms(), data.rooms().size());
        checkCount(errors, "courses", expectedCounts.courses(), data.courses().size());
        checkCount(errors, "students", expectedCounts.students(), data.students().size());
        return errors;
    }
    private static void checkCount(List<String> errors, String label, Integer expected, int actual) {
        if (expected != null && expected != actual) errors.add("Expected " + expected + " " + label + ", found " + actual + ".");
    }
}
