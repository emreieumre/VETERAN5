import java.time.LocalDate;
import java.util.*;


public final class ConstraintChecker {
    static record RoomSlot(String room, String slot) {}
    static record StudentSlot(String student, String slot) {}
    static record StudentDay(String student, LocalDate date) {}
    public static final class State {
        final DatasetSnapshot data;
        final PlanningConfig config;
        final Map<String, Assignment> assignmentByExam = new LinkedHashMap<>();
        final Set<RoomSlot> occupiedRoomSlots = new HashSet<>();
        final Set<StudentSlot> occupiedStudentSlots = new HashSet<>();
        final Map<StudentDay, Integer> studentDayCount = new HashMap<>();
        public State(DatasetSnapshot data, PlanningConfig config) { this.data = data; this.config = config; }
        public List<Assignment> assignments() { return List.copyOf(assignmentByExam.values()); }
        void assign(Exam exam, Classroom room, TimeSlot slot) {
            assignmentByExam.put(exam.examId(), new Assignment(exam.examId(), room.roomId(), slot.slotId()));
            occupiedRoomSlots.add(new RoomSlot(room.roomId(), slot.slotId()));
            for (String student : data.studentsFor(exam.courseId())) {
                occupiedStudentSlots.add(new StudentSlot(student, slot.slotId()));
                studentDayCount.merge(new StudentDay(student, slot.date()), 1, Integer::sum);
            }
        }
        void undo(Exam exam, Classroom room, TimeSlot slot) {
            assignmentByExam.remove(exam.examId()); occupiedRoomSlots.remove(new RoomSlot(room.roomId(), slot.slotId()));
            for (String student : data.studentsFor(exam.courseId())) {
                occupiedStudentSlots.remove(new StudentSlot(student, slot.slotId()));
                studentDayCount.compute(new StudentDay(student, slot.date()), (key, count) -> count == 1 ? null : count - 1);
            }
        }
    }
    public boolean canAssign(Exam exam, Classroom room, TimeSlot slot, State state) {
        if (!exam.equals(state.data.exams().get(exam.examId())) || !room.equals(state.data.rooms().get(room.roomId())) || !slot.equals(state.config.slot(slot.slotId()))) return false;
        if (state.assignmentByExam.containsKey(exam.examId())) return false;
        Set<String> students = state.data.studentsFor(exam.courseId());
        if (!room.canSeat(students.size())) return false;
        // PlanningConfig guarantees distinct, non-overlapping slots.
        if (state.occupiedRoomSlots.contains(new RoomSlot(room.roomId(), slot.slotId()))) return false;
        for (String student : students) {
            if (state.occupiedStudentSlots.contains(new StudentSlot(student, slot.slotId()))) return false;
            LocalDate date = slot.date();
            if (state.studentDayCount.getOrDefault(new StudentDay(student, date), 0) >= 2) return false;
            if (state.studentDayCount.containsKey(new StudentDay(student, date.minusDays(1))) || state.studentDayCount.containsKey(new StudentDay(student, date.plusDays(1)))) return false;
        }
        return true;
    }
}
