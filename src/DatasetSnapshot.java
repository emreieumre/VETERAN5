import java.util.*;


public final class DatasetSnapshot {
    private final Map<String, Student> students;
    private final Map<String, Course> courses;
    private final Map<String, Classroom> rooms;
    private final Map<String, Exam> exams;
    private final Set<Enrollment> enrollments;
    private final Map<String, Set<String>> byCourse;
    private final long revision;

    public DatasetSnapshot(Map<String, Student> students, Map<String, Course> courses,
                           Map<String, Classroom> rooms, Map<String, Exam> exams, Set<Enrollment> enrollments, long revision) {
        this.students = Map.copyOf(students); this.courses = Map.copyOf(courses);
        this.rooms = Map.copyOf(rooms); this.exams = Map.copyOf(exams);
        this.enrollments = Set.copyOf(enrollments); this.revision = revision;
        Map<String, Set<String>> index = new HashMap<>();
        for (Enrollment e : enrollments) index.computeIfAbsent(e.courseId(), k -> new HashSet<>()).add(e.studentId());
        index.replaceAll((k, v) -> Set.copyOf(v)); byCourse = Map.copyOf(index);
    }
    public static DatasetSnapshot empty() { return new DatasetSnapshot(Map.of(), Map.of(), Map.of(), Map.of(), Set.of(), 0); }
    public Map<String, Student> students() { return students; }
    public Map<String, Course> courses() { return courses; }
    public Map<String, Classroom> rooms() { return rooms; }
    public Map<String, Exam> exams() { return exams; }
    public Set<Enrollment> enrollments() { return enrollments; }
    public long revision() { return revision; }
    public Set<String> studentsFor(String courseId) { return byCourse.getOrDefault(courseId, Set.of()); }
    public List<String> validate() {
        List<String> errors = new ArrayList<>();
        students.forEach((k,v) -> { if (!k.equals(v.getId())) errors.add("Invalid student key: " + k); });
        courses.forEach((k,v) -> { if (!k.equals(v.getId())) errors.add("Invalid course key: " + k); });
        rooms.forEach((k,v) -> { if (!k.equals(v.getId())) errors.add("Invalid room key: " + k); });
        Set<String> examined = new HashSet<>();
        exams.forEach((k,e) -> {
            if (!k.equals(e.getId())) errors.add("Invalid exam key: " + k);
            if (!courses.containsKey(e.courseId())) errors.add("Exam " + k + ": unknown course " + e.courseId());
            if (!examined.add(e.courseId())) errors.add("More than one exam for course " + e.courseId());
        });
        for (Enrollment e : enrollments) {
            if (!students.containsKey(e.studentId())) errors.add("Enrollment: unknown student " + e.studentId());
            if (!courses.containsKey(e.courseId())) errors.add("Enrollment: unknown course " + e.courseId());
        }
        return errors;
    }
}
