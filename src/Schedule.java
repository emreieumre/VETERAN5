import java.util.*;

public final class Schedule {
    private final long revision;
    private final List<Assignment> assignments;
    private final DatasetSnapshot data;
    private final PlanningConfig config;
    public Schedule(DatasetSnapshot data, PlanningConfig config, List<Assignment> assignments) {
        this.data = Objects.requireNonNull(data); this.config = Objects.requireNonNull(config);
        this.revision = data.revision(); this.assignments = List.copyOf(assignments);
    }
    public long revision() { return revision; }
    public List<Assignment> assignments() { return assignments; }
    public DatasetSnapshot data() { return data; }
    public PlanningConfig config() { return config; }
    public List<Assignment> filter(ScheduleQuery query) {
        return assignments.stream().filter(a -> {
            Exam e = data.exams().get(a.examId()); TimeSlot s = config.slot(a.slotId());
            return ScheduleQuery.matches(query.courseId(), e.courseId()) && ScheduleQuery.matches(query.roomId(), a.roomId())
                && (query.date() == null || query.date().equals(s.date()))
                && (query.studentId() == null || query.studentId().isBlank() || data.studentsFor(e.courseId()).contains(query.studentId()));
        }).sorted(Comparator.comparing((Assignment a) -> config.slot(a.slotId()).date())
            .thenComparing(a -> config.slot(a.slotId()).start())
            .thenComparing(a -> data.exams().get(a.examId()).courseId()).thenComparing(Assignment::roomId)).toList();
    }
    /** Rebuild independent occupancy indexes rather than trusting the solver state. */
    public List<Violation> validate(DatasetSnapshot snapshot, PlanningConfig configuration) {
        List<Violation> errors = new ArrayList<>();
        if (revision != snapshot.revision()) errors.add(new Violation("REVISION", "Schedule is stale."));
        for (String error : configuration.validate(snapshot)) errors.add(new Violation("INPUT", error));
        Set<String> seen = new HashSet<>();
        Map<String, List<TimeSlot>> roomTimes = new HashMap<>(), studentTimes = new HashMap<>();
        Map<String, Map<java.time.LocalDate, Integer>> studentDays = new HashMap<>();
        for (Assignment a : assignments) {
            if (!seen.add(a.examId())) errors.add(new Violation("C-04", "Repeated exam " + a.examId()));
            Exam exam = snapshot.exams().get(a.examId()); Classroom room = snapshot.rooms().get(a.roomId()); TimeSlot slot = configuration.slot(a.slotId());
            if (exam == null || room == null || slot == null) { errors.add(new Violation("C-04", "Unknown reference: " + a)); continue; }
            Set<String> students = snapshot.studentsFor(exam.courseId());
            if (!room.canSeat(students.size())) errors.add(new Violation("C-03", "Capacity exceeded: " + a));
            List<TimeSlot> rt = roomTimes.computeIfAbsent(room.roomId(), k -> new ArrayList<>());
            if (rt.stream().anyMatch(slot::overlaps)) errors.add(new Violation("C-05", "Room conflict: " + room.roomId())); rt.add(slot);
            for (String student : students) {
                List<TimeSlot> st = studentTimes.computeIfAbsent(student, k -> new ArrayList<>());
                if (st.stream().anyMatch(slot::overlaps)) errors.add(new Violation("OVERLAP", "Student conflict: " + student)); st.add(slot);
                Map<java.time.LocalDate,Integer> days = studentDays.computeIfAbsent(student, k -> new HashMap<>());
                if (days.containsKey(slot.date().minusDays(1)) || days.containsKey(slot.date().plusDays(1))) errors.add(new Violation("C-01", "Adjacent exams: " + student));
                if (days.merge(slot.date(), 1, Integer::sum) > 2) errors.add(new Violation("C-02", "More than two exams: " + student));
            }
        }
        for (String id : snapshot.exams().keySet()) if (!seen.contains(id)) errors.add(new Violation("C-04", "Missing exam " + id));
        return List.copyOf(errors);
    }
}
