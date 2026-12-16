import javax.swing.*;
import java.util.*;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.function.*;

/** Coordinates the application. Public commands are called on the Swing EDT. */
public final class AppController {
    private final DataManager dataManager = new DataManager();
    private final ExamScheduler scheduler = new ExamScheduler();
    private MainWindow window;
    private Schedule schedule;
    private AtomicBoolean cancellation;
    public void attach(MainWindow window) { this.window = Objects.requireNonNull(window); }
    public DatasetSnapshot snapshot() { return dataManager.snapshot(); }
    public Schedule currentSchedule() { return schedule != null && schedule.revision() == snapshot().revision() ? schedule : null; }
    public boolean isBusy() { return cancellation != null; }
    public void cancel() {
        if (cancellation != null) { cancellation.set(true); window.status("Cancellation requested..."); }
    }
    public void importFiles(DataManager.Fileset files, PlanningConfig config) {
        run("Importing CSV files...", flag -> dataManager.importFiles(files, config, flag::get), result -> {
            if (result.success()) { invalidate(); window.refreshData(); window.status("Imported four datasets. Revision " + result.revision() + ". Generate a new schedule."); }
            else { window.showMessages("Import not committed", result.errors()); window.status("Import did not change the previous dataset."); }
        });
    }
    public void edit(EditCommand command) {
        if (isBusy()) return;
        EditResult result = dataManager.applyEdit(command);
        if (result.success()) { invalidate(); window.refreshData(); window.status("Record updated. Revision " + result.revision() + ". Generate a new schedule."); }
        else window.showMessages("Edit rejected", result.errors());
    }
    public void planningChanged() {
        if (schedule != null) { invalidate(); window.status("Planning configuration changed. Generate a new schedule."); }
    }
    private void invalidate() { schedule = null; window.refreshSchedule(); }
    public void generate(PlanningConfig config) {
        if (isBusy()) return;
        DatasetSnapshot frozen = snapshot();
        if (frozen.revision() == 0) { window.showMessages("No data", List.of("Import the four CSV datasets or add records first.")); return; }
        run("Searching for a valid timetable...", flag -> scheduler.generate(frozen, config, flag::get), result -> {
            if (result.status() == ScheduleResult.Status.SUCCESS && cancellation.get()) {
                window.status("Generation cancelled; no new schedule published."); return;
            }
            if (result.status() == ScheduleResult.Status.SUCCESS && frozen.revision() == snapshot().revision()) {
                schedule = result.schedule(); window.refreshSchedule(); window.showTimetable();
                window.status("Valid schedule: " + schedule.assignments().size() + " exams; " + result.visitedNodes() + " search nodes.");
            } else {
                window.status("Generation: " + (result.status() == ScheduleResult.Status.SUCCESS ? "STALE" : result.status()) + ".");
                window.showMessages("Generation result", result.status() == ScheduleResult.Status.SUCCESS ? List.of("Dataset changed; result discarded.") : result.messages());
            }
        });
    }
    public List<Assignment> view(ScheduleQuery query) {
        Schedule current = currentSchedule(); return current == null ? List.of() : current.filter(query);
    }
    private <T> void run(String message, Function<AtomicBoolean,T> job, Consumer<T> completed) {
        if (isBusy()) return;
        AtomicBoolean flag = new AtomicBoolean(false); cancellation = flag; window.setBusy(true); window.status(message);
        new SwingWorker<T,Void>() {
            @Override protected T doInBackground() { return job.apply(flag); }
            @Override protected void done() {
                try { T result = get(); completed.accept(result); }
                catch (Exception e) { window.status("Operation failed."); window.showMessages("Operation failed", List.of(String.valueOf(e.getCause() == null ? e : e.getCause()))); }
                finally { cancellation = null; window.setBusy(false); }
            }
        }.execute();
    }
}
