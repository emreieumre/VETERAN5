import javax.swing.*;
import javax.swing.table.DefaultTableModel;
import java.awt.*;
import java.lang.reflect.Field;
import java.nio.file.*;
import java.util.Comparator;
import java.util.concurrent.atomic.AtomicReference;

public class MainWindowTest {
    private static Object field(MainWindow w,String name) {
        try {
            Field f=MainWindow.class.getDeclaredField(name);
            f.setAccessible(true);
            return f.get(w);
        } catch(ReflectiveOperationException e) { throw new AssertionError(e); }
    }
    private static JButton button(Container parent,String label) {
        for(Component c:parent.getComponents()) {
            if(c instanceof JButton b && label.equals(b.getText())) return b;
            if(c instanceof Container nested) {
                JButton result=button(nested,label);
                if(result!=null) return result;
            }
        }
        return null;
    }
    private static void waitForWork(AppController c) throws Exception {
        for(int i=0;i<400;i++) {
            boolean[] ready={false};
            SwingUtilities.invokeAndWait(()->ready[0]=!c.isBusy());
            if(ready[0]) return;
            Thread.sleep(25);
        }
        throw new AssertionError("Operation timed out");
    }
    public static void main(String[] args) throws Exception {
        if(GraphicsEnvironment.isHeadless()) {
            System.out.println("SKIP: MainWindowTest requires a graphical display.");
            return;
        }
        Path temp=Files.createTempDirectory("scheduler-ui-test");
        AtomicReference<MainWindow> window=new AtomicReference<>();
        AppController controller=new AppController();
        try {
            Path r=temp.resolve("rooms.csv"),c=temp.resolve("courses.csv"),
                    s=temp.resolve("students.csv"),a=temp.resolve("attendance.csv");
            Files.writeString(r,"roomId,capacity\nR1,10\n");
            Files.writeString(c,"courseId,title\nC1,Math\nC2,Physics\n");
            Files.writeString(s,"studentId,name\nS1,Alice\n");
            Files.writeString(a,"studentId,courseId\nS1,C1\nS1,C2\n");
            SwingUtilities.invokeAndWait(()->{
                MainWindow w=new MainWindow(controller);
                w.setVisible(true); window.set(w);
                controller.importFiles(new DataManager.Fileset(r,c,s,a),null);
            });
            waitForWork(controller);
            SwingUtilities.invokeAndWait(()->{
                MainWindow w=window.get();
                JTabbedPane tabs=(JTabbedPane)field(w,"tabs");
                tabs.setSelectedIndex(tabs.indexOfTab("Generate"));
                JSpinner spinner=(JSpinner)field(w,"dayCount");
                spinner.setValue(2);
                JButton generate=button(w,"Generate timetable");
                if(generate==null || !generate.isEnabled()) throw new AssertionError("Generate button unavailable");
                generate.doClick();
            });
            waitForWork(controller);
            SwingUtilities.invokeAndWait(()->{
                MainWindow w=window.get();
                Schedule schedule=controller.currentSchedule();
                if(schedule==null || schedule.config().dates().size()!=2) throw new AssertionError("Incorrect generated day count");
                DefaultTableModel model=(DefaultTableModel)field(w,"timetableModel");
                if(model.getRowCount()!=2) throw new AssertionError("Wrong timetable row count");
                JTabbedPane tabs=(JTabbedPane)field(w,"tabs");
                if(!"Timetable".equals(tabs.getTitleAt(tabs.getSelectedIndex()))) throw new AssertionError("Timetable tab not opened");
                ((JSpinner)field(w,"dayCount")).setValue(3);
                if(controller.currentSchedule()!=null || model.getRowCount()!=0) throw new AssertionError("Old schedule not invalidated");
            });
            System.out.println("PASS: MainWindowTest");
        } finally {
            if(window.get()!=null) SwingUtilities.invokeAndWait(window.get()::dispose);
            try(var files=Files.walk(temp)) {
                for(Path f:files.sorted(Comparator.reverseOrder()).toList()) Files.deleteIfExists(f);
            }
        }
    }
}
