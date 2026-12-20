
public class RunAllTests {
    public static void main(String[] args) throws Exception {
        ConstraintCheckerTest.main(new String[0]);
        ExamSchedulerTest.main(new String[0]);
        DataManagerTest.main(new String[0]);
        ScheduleTest.main(new String[0]);
        System.out.println("All automated tests passed.");
        if(args.length>0 && args[0].equals("--ui")) MainWindowTest.main(new String[0]);
    }
}
