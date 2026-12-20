import java.nio.file.*;
import java.time.*;
import java.util.*;

/** Integration tests for the four original instructor files, without rewriting them. */
public final class InstructorDataTests {
    private static int checks;
    private static void check(boolean ok, String msg) {
        if (!ok) throw new AssertionError(msg);
        System.out.println("PASS: " + msg);
        checks++;
    }
    public static void main(String[] args) throws Exception {
        Path p = Path.of(args.length == 0 ? "tests/fixtures/instructor-data" : args[0]);
        DataManager.Fileset files = new DataManager.Fileset(
            p.resolve("AllClassroomsAndTheirCapacities.csv"), p.resolve("AllCourses.csv"),
            p.resolve("AllStudents.csv"), p.resolve("AllAttendanceLists.csv"));
        DataManager manager = new DataManager();
        ImportResult imported = manager.importFiles(files, null);
        check(imported.success(), "Original instructor files import directly: " + imported.errors());
        DatasetSnapshot data = manager.snapshot();
        check(data.rooms().size() == 10 && data.courses().size() == 20 && data.students().size() == 250,
            "10 classrooms, 20 courses, 250 students");
        check(data.exams().size() == 20 && data.enrollments().size() == 800,
            "20 exams and 800 student-course registrations");
        check(data.rooms().values().stream().allMatch(r -> r.capacity() == 40), "All room capacities are 40");
        check(data.courses().keySet().stream().allMatch(c -> data.studentsFor(c).size() == 40),
            "Exactly 40 enrollments per course");
        check(data.students().values().stream().allMatch(s -> s.studentId().equals(s.name()))
            && data.courses().values().stream().allMatch(c -> c.courseId().equals(c.title())),
            "Missing names/titles use supplied IDs");

        List<LocalDate> dates = new ArrayList<>();
        List<TimeSlot> slots = new ArrayList<>();
        for (int i = 0; i < 10; i++) {
            LocalDate date = LocalDate.of(2027,1,4).plusDays(2L*i);
            dates.add(date);
            slots.add(new TimeSlot("D"+(i+1)+"A",date,LocalTime.of(9,0),LocalTime.of(10,0)));
            slots.add(new TimeSlot("D"+(i+1)+"B",date,LocalTime.of(11,0),LocalTime.of(12,0)));
        }
        PlanningConfig cfg = new PlanningConfig(dates,slots,new PlanningConfig.Counts(10,10,20,250));
        long start = System.nanoTime();
        ScheduleResult result = new ExamScheduler().generate(data,cfg,()->System.nanoTime()-start>15_000_000_000L);
        check(result.status() == ScheduleResult.Status.SUCCESS, "Real data generate a schedule: "+ result.status());
        check(result.schedule().assignments().size() == 20, "All 20 exams assigned");
        check(result.schedule().validate(data,cfg).isEmpty(), "Independent verification: no constraint violations");
        check(result.schedule().filter(new ScheduleQuery("Std_ID_170",null,null,null)).size()
            == data.enrollments().stream().filter(e -> e.studentId().equals("Std_ID_170")).count(),
            "Student schedule matches attendance data");
        System.out.printf("Search: %d nodes, %.3f seconds%n",result.visitedNodes(),(System.nanoTime()-start)/1e9);

        Path bad = Files.createTempFile("bad-attendance", ".csv");
        try {
            for (String body : List.of("CourseCode_01\n['Std_ID_999']\n",
                "CourseCode_01\n['Std_ID_001'\n",
                "CourseCode_01\n['Std_ID_001', 'Std_ID_001']\n",
                "NotACourse\n[]\n",
                "CourseCode_01\n[]\nCourseCode_01\n[]\n",
                "CourseCode_01\n")) {
                Files.writeString(bad,body);
                ImportResult invalid = manager.importFiles(new DataManager.Fileset(
                    files.classrooms(), files.courses(), files.students(), bad), null);
                check(!invalid.success() && manager.snapshot()==data, "Invalid original attendance rejected; previous data retained (" + invalid.errors().get(0) + ")");
            }
        } finally { Files.deleteIfExists(bad); }
        System.out.println("All "+checks+" instructor-data checks passed.");
    }
}
