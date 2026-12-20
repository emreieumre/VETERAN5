import java.nio.file.Path;
import java.time.LocalTime;
import java.util.*;

/** Tests automatic planning using only the number of consecutive days. */
public class ExamSchedulerTest {
    private static int passed;
    private static void check(boolean condition, String name) {
        if (!condition) throw new AssertionError(name);
        passed++;
        System.out.println("PASS: " + name);
    }

    private static DatasetSnapshot dataset(int examCount) {
        Map<String,Course> courses = new HashMap<>();
        Map<String,Exam> exams = new HashMap<>();
        Set<Enrollment> enrollments = new HashSet<>();
        for (int i = 1; i <= examCount; i++) {
            String id = "C"+i;
            courses.put(id,new Course(id,"Course "+i));
            exams.put("E"+i,new Exam("E"+i,id));
            enrollments.add(new Enrollment("S1",id));
        }
        return new DatasetSnapshot(Map.of("S1",new Student("S1","Student")),
                courses, Map.of("R1",new Classroom("R1",1)), exams, enrollments, 1);
    }

    private static ScheduleResult generate(DatasetSnapshot d,int days) {
        long start=System.nanoTime();
        return new ExamScheduler().generate(d,PlanningConfig.forDays(days,d),
                ()->System.nanoTime()-start>15_000_000_000L);
    }

    public static void main(String[] args) {
        DatasetSnapshot three=dataset(3);
        PlanningConfig config=PlanningConfig.forDays(3,three);
        check(config.dates().size()==3 && config.slots().size()==12,"Day count produces four slots per day");
        check(config.dates().get(0).plusDays(2).equals(config.dates().get(2)),"Days are consecutive");
        check(config.slot("D1S1").start().equals(LocalTime.of(9,0)) &&
                config.slot("D3S4").end().equals(LocalTime.of(16,0)),"Daily times automatically created");
        check(config.expectedCounts().equals(new PlanningConfig.Counts(3,1,3,1)),"Imported quantities frozen");
        check(generate(dataset(2),1).status()==ScheduleResult.Status.SUCCESS,"Exactly two exams in one day allowed");
        check(generate(three,1).status()==ScheduleResult.Status.INFEASIBLE,"Three exams in one day impossible");
        check(generate(three,2).status()==ScheduleResult.Status.INFEASIBLE,"Two consecutive days do not solve conflict");
        ScheduleResult result=generate(three,3);
        check(result.status()==ScheduleResult.Status.SUCCESS,"Three days allow three exams");
        check(result.schedule().assignments().size()==3 && result.schedule().validate(three,config).isEmpty(),
                "All exams placed without violating a constraint");
        check(new ExamScheduler().generate(three,config,()->true).status()==ScheduleResult.Status.CANCELLED,
                "Cancellation handled separately");
        try {
            PlanningConfig.forDays(0,three);
            throw new AssertionError("Zero days accepted");
        } catch (IllegalArgumentException expected) { check(true,"Zero days rejected"); }

        Path p=Path.of(args.length>0?args[0]:"tests/fixtures/instructor-data");
        DataManager dm=new DataManager();
        ImportResult imported=dm.importFiles(new DataManager.Fileset(
                p.resolve("AllClassroomsAndTheirCapacities.csv"),p.resolve("AllCourses.csv"),
                p.resolve("AllStudents.csv"),p.resolve("AllAttendanceLists.csv")),null);
        check(imported.success(),"Instructor data imported: "+imported.errors());
        DatasetSnapshot real=dm.snapshot();
        check(generate(real,10).status()==ScheduleResult.Status.INFEASIBLE,"Instructor data: ten days infeasible");
        ScheduleResult eleven=generate(real,11);
        check(eleven.status()==ScheduleResult.Status.SUCCESS,"Instructor data: eleven days feasible");
        check(eleven.schedule().assignments().size()==20,"All twenty instructor exams scheduled");
        check(eleven.schedule().validate(real,PlanningConfig.forDays(11,real)).isEmpty(),"All instructor constraints verified");
        check(eleven.schedule().assignments().stream().map(Assignment::roomId).distinct().count()==10,
                "All ten classrooms used in the instructor example");
        System.out.println("ExamSchedulerTest: " + passed + " passed");
    }
}
