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
            ScheduleResult dense = denseSchedule(data, config, cancelled);
            if (dense != null) return dense;
            search = new Search(data, config, cancelled);
            ScheduleResult.Status status = search.solve();
            if (cancelled.getAsBoolean() || status == ScheduleResult.Status.CANCELLED) return result(ScheduleResult.Status.CANCELLED, "Generation cancelled.", search.nodes);
            if (status != ScheduleResult.Status.SUCCESS) return result(status, "No valid timetable for these days and time slots. Try increasing the number of days or check the imported data.", search.nodes);
            return verified(data, config, search.state.assignments(), search.nodes);
        } catch (RuntimeException | StackOverflowError ex) {
            return result(ScheduleResult.Status.ERROR, "Search failed: " + ex, search == null ? 0 : search.nodes);
        }
    }
    private static ScheduleResult result(ScheduleResult.Status status, String message, long nodes) {
        return new ScheduleResult(status, null, List.of(message), nodes);
    }
    private static ScheduleResult verified(DatasetSnapshot data, PlanningConfig config, List<Assignment> assignments, long nodes) {
        Schedule schedule = new Schedule(data, config, assignments);
        List<Violation> violations = schedule.validate(data, config);
        if (!violations.isEmpty()) return new ScheduleResult(ScheduleResult.Status.ERROR, null, violations.stream().map(Violation::toString).toList(), nodes);
        return new ScheduleResult(ScheduleResult.Status.SUCCESS, schedule, List.of("Verified schedule generated."), nodes);
    }

    private ScheduleResult denseSchedule(DatasetSnapshot data, PlanningConfig config, BooleanSupplier cancelled) {
        List<Exam> exams = data.exams().values().stream().sorted(Comparator.comparing(Exam::examId)).toList();
        int n = exams.size();
        if (n < 2 || n > 24) return null;
        List<Set<String>> enrolled = exams.stream().map(e -> data.studentsFor(e.courseId())).toList();
        for (int i=0;i<n;i++) for (int j=i+1;j<n;j++)
            if (Collections.disjoint(enrolled.get(i), enrolled.get(j))) return null;
        Map<java.time.LocalDate,List<TimeSlot>> byDay = new TreeMap<>();
        for (TimeSlot t : config.slots()) byDay.computeIfAbsent(t.date(), d -> new ArrayList<>()).add(t);
        int perDay = byDay.values().iterator().next().size();
        if (perDay > 4 || byDay.values().stream().anyMatch(s -> s.size()!=perDay)) return null;
        List<List<TimeSlot>> usable = new ArrayList<>();
        java.time.LocalDate last = null;
        for (var entry : byDay.entrySet()) {
            if (last != null && entry.getKey().equals(last.plusDays(1))) continue;
            entry.getValue().sort(Comparator.comparing(TimeSlot::start));
            usable.add(entry.getValue()); last = entry.getKey();
        }
        String impossible = "No valid timetable for these days and time slots. Try increasing the number of days or check the imported data.";
        if (n > usable.size()*perDay) return result(ScheduleResult.Status.INFEASIBLE, impossible, 0);
        List<Classroom> rooms = data.rooms().values().stream().sorted(Comparator.comparing(Classroom::roomId)).toList();
        for (Set<String> students : enrolled)
            if (rooms.stream().noneMatch(r -> r.canSeat(students.size())))
                return result(ScheduleResult.Status.INFEASIBLE, "No classroom has sufficient capacity for an exam.", 0);
        DenseSearch search = new DenseSearch(enrolled, perDay, cancelled);
        boolean success = search.solve((1L<<n)-1, usable.size());
        if (cancelled.getAsBoolean()) return result(ScheduleResult.Status.CANCELLED, "Generation cancelled.", search.nodes);
        if (!success) return result(ScheduleResult.Status.INFEASIBLE, impossible, search.nodes);
        List<Assignment> assignments = new ArrayList<>();
        Map<String,Integer> roomUses = new HashMap<>();
        for (int d=0;d<search.chosen.size();d++) {
            long mask=search.chosen.get(d);
            int slotIndex=0;
            while (mask!=0) {
                int i=Long.numberOfTrailingZeros(mask); mask &= mask-1;
                Classroom room=rooms.stream().filter(r -> r.canSeat(enrolled.get(i).size()))
                        .min(Comparator.<Classroom>comparingInt(r -> roomUses.getOrDefault(r.roomId(),0))
                                .thenComparing(Classroom::roomId)).orElseThrow();
                roomUses.merge(room.roomId(),1,Integer::sum);
                assignments.add(new Assignment(exams.get(i).examId(),room.roomId(),usable.get(d).get(slotIndex++).slotId()));
            }
        }
        return verified(data, config, assignments, search.nodes);
    }

    private static final class DenseSearch {
        final List<List<Long>> groups = new ArrayList<>();
        final List<Long> chosen = new ArrayList<>();
        final Set<Long> failed = new HashSet<>();
        final int n, perDay;
        final boolean[][][] badTriple;
        final BooleanSupplier cancelled;
        long nodes;
        DenseSearch(List<Set<String>> enrolled, int perDay, BooleanSupplier cancelled) {
            n=enrolled.size(); this.perDay=perDay; this.cancelled=cancelled;
            badTriple=new boolean[n][n][n];
            for (int i=0;i<n;i++) groups.add(new ArrayList<>());
            for (int i=0;i<n;i++) for (int j=i+1;j<n;j++) {
                Set<String> common=new HashSet<>(enrolled.get(i)); common.retainAll(enrolled.get(j));
                for (int k=j+1;k<n;k++) badTriple[i][j][k]=!Collections.disjoint(common,enrolled.get(k));
            }
            build(0,0,0);
            for (List<Long> options:groups) options.sort(Comparator.<Long>comparingInt(Long::bitCount).reversed().thenComparingLong(Long::longValue));
        }
        void build(int next,long mask,int size) {
            if (cancelled.getAsBoolean()) return;
            if (size>0) for (long bits=mask; bits!=0; bits&=bits-1)
                groups.get(Long.numberOfTrailingZeros(bits)).add(mask);
            if (size==perDay) return;
            for (int k=next;k<n;k++) {
                boolean valid=true;
                for (long a=mask;a!=0&&valid;a&=a-1) {
                    int i=Long.numberOfTrailingZeros(a);
                    for (long b=a&(a-1);b!=0;b&=b-1)
                        if (badTriple[i][Long.numberOfTrailingZeros(b)][k]) { valid=false; break; }
                }
                if (valid) build(k+1,mask|(1L<<k),size+1);
            }
        }
        boolean solve(long remaining,int days) {
            if (cancelled.getAsBoolean()) return false;
            nodes++;
            if (remaining==0) return true;
            int count=Long.bitCount(remaining);
            if (days==0 || count>days*perDay) return false;
            days=Math.min(days,count);
            long key=(remaining<<6)|days;
            if (failed.contains(key)) return false;
            int minSize=Math.max(1,count-(days-1)*perDay);
            List<Long> best=null;
            // Pick the uncovered exam with the fewest feasible daily groups.
            for (long bits=remaining;bits!=0;bits&=bits-1) {
                List<Long> options=new ArrayList<>();
                for (long group:groups.get(Long.numberOfTrailingZeros(bits)))
                    if ((group&remaining)==group && Long.bitCount(group)>=minSize) options.add(group);
                if (options.isEmpty()) { failed.add(key); return false; }
                if (best==null || options.size()<best.size()) best=options;
                if (best.size()==1) break;
            }
            for (long group:best) {
                chosen.add(group);
                if (solve(remaining^group,days-1)) return true;
                chosen.remove(chosen.size()-1);
                if (cancelled.getAsBoolean()) return false;
            }
            failed.add(key); return false;
        }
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
            if (cancelled.getAsBoolean()) return ScheduleResult.Status.CANCELLED;
            nodes++;
            if (state.assignmentByExam.size() == exams.size()) return ScheduleResult.Status.SUCCESS;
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
