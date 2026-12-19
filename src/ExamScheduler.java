import java.util.*;
import java.util.function.BooleanSupplier;


public final class ExamScheduler {
    private record Candidate(Classroom room, TimeSlot slot) {}
    private final ConstraintChecker checker = new ConstraintChecker();
    public ScheduleResult generate(DatasetSnapshot data, PlanningConfig config, BooleanSupplier cancelled) {
        Search search = null;
        try {
            if (cancelled.getAsBoolean()) return result(ScheduleResult.Status.CANCELLED, "Generation cancelled.", 0);
            List<String> errors = config.validate(data);
            if (!errors.isEmpty()) return new ScheduleResult(ScheduleResult.Status.INVALID_INPUT, null, errors, 0);
            search = new Search(data, config, cancelled);
            ScheduleResult.Status status = search.solve();
            if (cancelled.getAsBoolean() || status == ScheduleResult.Status.CANCELLED) return result(ScheduleResult.Status.CANCELLED, "Generation cancelled.", search.nodes);
            if (status != ScheduleResult.Status.SUCCESS) return result(status, "No valid timetable exists under the current data and constraints.", search.nodes);
            Schedule schedule = new Schedule(data, config, search.state.assignments());
            List<Violation> violations = schedule.validate(data, config);
            if (!violations.isEmpty()) return new ScheduleResult(ScheduleResult.Status.ERROR, null, violations.stream().map(Violation::toString).toList(), search.nodes);
            return new ScheduleResult(ScheduleResult.Status.SUCCESS, schedule, List.of("Verified schedule generated."), search.nodes);
        } catch (RuntimeException | StackOverflowError ex) {
            return result(ScheduleResult.Status.ERROR, "Search failed: " + ex, search == null ? 0 : search.nodes);
        }
    }
    private static ScheduleResult result(ScheduleResult.Status status, String message, long nodes) {
        return new ScheduleResult(status, null, List.of(message), nodes);
    }
    private final class Search {
        final ConstraintChecker.State state;
        final BooleanSupplier cancelled;
        final List<Exam> exams;
        final Map<String,List<Candidate>> domains = new HashMap<>();
        long nodes;
        Search(DatasetSnapshot data, PlanningConfig config, BooleanSupplier cancelled) {
            state = new ConstraintChecker.State(data, config); this.cancelled = cancelled;
            exams = data.exams().values().stream().sorted(Comparator.<Exam>comparingInt(e -> data.studentsFor(e.courseId()).size()).reversed().thenComparing(Exam::examId)).toList();
            List<Classroom> rooms = data.rooms().values().stream().sorted(Comparator.comparing(Classroom::roomId)).toList();
            List<TimeSlot> slots = config.slots().stream().sorted(Comparator.comparing(TimeSlot::date).thenComparing(TimeSlot::start).thenComparing(TimeSlot::slotId)).toList();
            for (Exam exam : exams) {
                if (cancelled.getAsBoolean()) break;
                List<Candidate> domain = new ArrayList<>(); int n = data.studentsFor(exam.courseId()).size();
                for (TimeSlot slot : slots) for (Classroom room : rooms) if (room.canSeat(n)) domain.add(new Candidate(room, slot));
                domains.put(exam.examId(), domain);
            }
        }
        ScheduleResult.Status solve() {
            if (cancelled.getAsBoolean())
                return ScheduleResult.Status.CANCELLED;
            nodes++;
            if (state.assignmentByExam.size() == exams.size())
                return ScheduleResult.Status.SUCCESS;
            Exam chosen = null; List<Candidate> best = null;
            for (Exam exam : exams) {
                if (state.assignmentByExam.containsKey(exam.examId())) continue;
                List<Candidate> feasible = new ArrayList<>();
                for (Candidate candidate : domains.get(exam.examId())) {
                    if (cancelled.getAsBoolean()) return ScheduleResult.Status.CANCELLED;
                    if (checker.canAssign(exam, candidate.room(), candidate.slot(), state)) feasible.add(candidate);
                }
                if (feasible.isEmpty()) return ScheduleResult.Status.INFEASIBLE;
                if (best == null || feasible.size() < best.size()) { chosen = exam; best = feasible; }
            }
            for (Candidate c : best) {
                if (cancelled.getAsBoolean()) return ScheduleResult.Status.CANCELLED;
                state.assign(chosen, c.room(), c.slot());
                ScheduleResult.Status result = solve();
                if (result == ScheduleResult.Status.SUCCESS) return result;
                state.undo(chosen, c.room(), c.slot());
                if (result == ScheduleResult.Status.CANCELLED) return result;
            }
            return ScheduleResult.Status.INFEASIBLE;
        }
    }
}
