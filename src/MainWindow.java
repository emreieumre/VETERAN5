import javax.swing.*;
import javax.swing.event.*;
import javax.swing.table.*;
import java.awt.BorderLayout;
import java.awt.FlowLayout;
import java.awt.GridBagLayout;
import java.awt.GridBagConstraints;
import java.awt.Insets;
import java.awt.Dimension;
import java.nio.file.*;
import java.time.*;
import java.util.*;
import java.util.List;

/** Swing presentation only: commands go through AppController, not mutable domain objects. */
public final class MainWindow extends JFrame {
    private final AppController controller;
    private final JTabbedPane tabs = new JTabbedPane(), dataTabs = new JTabbedPane();
    private final JLabel status = new JLabel("Import CSV files to begin."), counts = new JLabel(), timetableStatus = new JLabel("No current schedule.");
    private final JProgressBar progress = new JProgressBar();
    private final JButton cancel = new JButton("Cancel operation");
    private final List<JComponent> locked = new ArrayList<>();
    private final JTextField[] paths = new JTextField[4];
    private final JLabel[] fileStatus = new JLabel[4];
    private final Map<EditCommand.Kind,JTable> tables = new EnumMap<>(EditCommand.Kind.class);
    private final JTextArea dates = new JTextArea(4, 28), slots = new JTextArea(6, 28);
    private final JTextField[] expected = {new JTextField(6),new JTextField(6),new JTextField(6),new JTextField(6)};
    private final JComboBox<String> studentFilter = new JComboBox<>(), courseFilter = new JComboBox<>(), roomFilter = new JComboBox<>(), dateFilter = new JComboBox<>();
    private final DefaultTableModel timetableModel = model("Course ID", "Course title", "Date", "Start", "End", "Room", "Students");
    private boolean updatingFilters;

    public MainWindow(AppController controller) {
        super("Exam Scheduler Application"); this.controller = controller; controller.attach(this);
        setDefaultCloseOperation(WindowConstants.EXIT_ON_CLOSE); setMinimumSize(new Dimension(850, 580)); setSize(1050, 720); setLocationRelativeTo(null);
        tabs.addTab("Import", importPanel()); tabs.addTab("Data", dataPanel()); tabs.addTab("Generate", planningPanel()); tabs.addTab("Timetable", timetablePanel()); tabs.addTab("Help", helpPanel());
        add(tabs, BorderLayout.CENTER);
        JPanel bottom = new JPanel(new BorderLayout(8, 0)); bottom.setBorder(BorderFactory.createEmptyBorder(5, 10, 5, 10)); bottom.add(status, BorderLayout.CENTER);
        JPanel job = new JPanel(new FlowLayout(FlowLayout.RIGHT)); progress.setPreferredSize(new Dimension(100, 16)); progress.setVisible(false); job.add(progress); cancel.setEnabled(false); cancel.addActionListener(e -> controller.cancel()); job.add(cancel); bottom.add(job, BorderLayout.EAST); add(bottom, BorderLayout.SOUTH);
        refreshData(); refreshSchedule();
    }
    private JPanel importPanel() {
        JPanel panel = new JPanel(new BorderLayout(8, 8)); panel.setBorder(BorderFactory.createEmptyBorder(15,15,15,15));
        panel.add(new JLabel("Select the four instructor CSV files (or the standard CSV format in Help)."), BorderLayout.NORTH);
        JPanel grid = new JPanel(new GridBagLayout()); String[] names = {"Classrooms and capacities", "Courses", "Students", "Attendance lists"};
        for (int i = 0; i < 4; i++) {
            final int index = i; paths[i] = new JTextField(35); locked.add(paths[i]);
            JButton browse = new JButton("Browse..."); locked.add(browse);
            fileStatus[i] = new JLabel("Not selected");
            paths[i].getDocument().addDocumentListener(listener(() -> fileStatus[index].setText(paths[index].getText().isBlank() ? "Not selected" : "Selected")));
            browse.addActionListener(e -> { JFileChooser chooser = new JFileChooser(); chooser.setFileFilter(new javax.swing.filechooser.FileNameExtensionFilter("CSV files", "csv")); if (chooser.showOpenDialog(this) == JFileChooser.APPROVE_OPTION) paths[index].setText(chooser.getSelectedFile().getAbsolutePath()); });
            put(grid, new JLabel(names[i]), 0,i,0); put(grid, paths[i],1,i,1); put(grid,browse,2,i,0); put(grid,fileStatus[i],3,i,0);
        }
        panel.add(grid, BorderLayout.CENTER);
        JButton importButton = new JButton("Import all four files"); locked.add(importButton);
        importButton.addActionListener(e -> { try {
            Path[] p = new Path[4]; for (int i = 0; i < 4; i++) p[i] = Path.of(Checks.required(paths[i].getText(), "CSV path " + (i+1)));
            // Planning dates may be entered after import. Expected quantities are enforced on generation.
            controller.importFiles(new DataManager.Fileset(p[0],p[1],p[2],p[3]), null);
        } catch (RuntimeException ex) { showMessages("Import", List.of(String.valueOf(ex.getMessage()))); } });
        JPanel actions = new JPanel(new FlowLayout(FlowLayout.RIGHT)); actions.add(importButton); panel.add(actions, BorderLayout.SOUTH); return panel;
    }
    private JPanel dataPanel() {
        JPanel panel = new JPanel(new BorderLayout());
        String[][] headings = {{"Student ID","Name"},{"Course ID","Title"},{"Room ID","Capacity"},{"Student ID","Course ID"},{"Exam ID","Course ID"}};
        for (EditCommand.Kind kind : EditCommand.Kind.values()) {
            JTable table = new JTable(model(headings[kind.ordinal()])); table.setAutoCreateRowSorter(true); table.setSelectionMode(ListSelectionModel.SINGLE_SELECTION); tables.put(kind,table);
            JPanel item = new JPanel(new BorderLayout()); JPanel top = new JPanel(new FlowLayout(FlowLayout.LEFT)); JTextField search = new JTextField(25); top.add(new JLabel("Search:")); top.add(search);
            search.getDocument().addDocumentListener(listener(() -> {
                @SuppressWarnings("unchecked") TableRowSorter<TableModel> sorter = (TableRowSorter<TableModel>) table.getRowSorter();
                sorter.setRowFilter(RowFilter.regexFilter("(?i)" + java.util.regex.Pattern.quote(search.getText())));
            }));
            for (EditCommand.Action action : EditCommand.Action.values()) { JButton b = new JButton(action.name().substring(0,1)+action.name().substring(1).toLowerCase(Locale.ROOT)); locked.add(b); b.addActionListener(e -> editDialog(kind, action)); top.add(b); }
            item.add(top,BorderLayout.NORTH); item.add(new JScrollPane(table),BorderLayout.CENTER); dataTabs.addTab(kind.name(), item);
        }
        panel.add(dataTabs, BorderLayout.CENTER); return panel;
    }
    private void editDialog(EditCommand.Kind kind, EditCommand.Action action) {
        JTable table = tables.get(kind); boolean add = action == EditCommand.Action.ADD, delete = action == EditCommand.Action.DELETE;
        int row = table.getSelectedRow(); if (!add && row < 0) { showMessages("Select a record", List.of("Choose a row first.")); return; }
        int m = row < 0 ? -1 : table.convertRowIndexToModel(row);
        String id = add ? "" : String.valueOf(table.getModel().getValueAt(m,0)); String old = add ? "" : String.valueOf(table.getModel().getValueAt(m,1));
        if (delete) {
            String message = "Delete " + id + (kind == EditCommand.Kind.ENROLLMENT ? " / " + old : "") + "?";
            if (kind == EditCommand.Kind.COURSE || kind == EditCommand.Kind.STUDENT) message += " Dependent enrollments and course exam, if applicable, will also be deleted.";
            if (JOptionPane.showConfirmDialog(this,message,"Confirm deletion",JOptionPane.YES_NO_OPTION) == JOptionPane.YES_OPTION)
                controller.edit(new EditCommand(kind,action,id,kind == EditCommand.Kind.ENROLLMENT ? old : null,null,true));
            return;
        }
        JTextField key = new JTextField(id,20), value = new JTextField(old,20); key.setEditable(add);
        JPanel fields = new JPanel(new GridBagLayout()); put(fields,new JLabel(table.getColumnName(0)),0,0,0); put(fields,key,1,0,1); put(fields,new JLabel(table.getColumnName(1)),0,1,0); put(fields,value,1,1,1);
        if (JOptionPane.showConfirmDialog(this,fields,action+" "+kind,JOptionPane.OK_CANCEL_OPTION) == JOptionPane.OK_OPTION) {
            try { controller.edit(new EditCommand(kind,action,key.getText(),kind == EditCommand.Kind.ENROLLMENT ? (add ? value.getText() : old) : null,value.getText(),false)); }
            catch (RuntimeException ex) { showMessages("Invalid record",List.of(String.valueOf(ex.getMessage()))); }
        }
    }
    private JPanel planningPanel() {
        JPanel p = new JPanel(new BorderLayout(8,8)); p.setBorder(BorderFactory.createEmptyBorder(12,12,12,12));
        JPanel body = new JPanel(new GridBagLayout()); put(body,counts,0,0,1);
        put(body,new JLabel("Exam dates (YYYY-MM-DD, one per line)"),0,1,1); put(body,new JScrollPane(dates),0,2,1);
        put(body,new JLabel("Time slots (slotId,date,start,end; one per line)"),0,3,1); put(body,new JScrollPane(slots),0,4,1);
        JPanel quantities = new JPanel(new FlowLayout(FlowLayout.LEFT)); String[] names = {"Days","Rooms","Courses","Students"};
        for (int i = 0; i < expected.length; i++) { quantities.add(new JLabel(names[i])); quantities.add(expected[i]); locked.add(expected[i]); expected[i].getDocument().addDocumentListener(listener(controller::planningChanged)); }
        put(body,new JLabel("Expected counts (optional; leave blank to freeze actual counts)"),0,5,1); put(body,quantities,0,6,1);
        locked.add(dates); locked.add(slots); dates.getDocument().addDocumentListener(listener(controller::planningChanged)); slots.getDocument().addDocumentListener(listener(controller::planningChanged));
        p.add(new JScrollPane(body),BorderLayout.CENTER);
        JPanel actions = new JPanel(new FlowLayout(FlowLayout.RIGHT)); JButton example = new JButton("Load illustrative dates / slots"); locked.add(example); example.addActionListener(e -> {
            int examCount = controller.snapshot().exams().size();
            int demoDays = Math.max(3, (examCount + 1) / 2);
            LocalDate startDate = LocalDate.of(2027, 1, 4);
            StringBuilder ds = new StringBuilder(), ts = new StringBuilder();
            // Two slots on each non-consecutive date allow at least one slot per exam.
            // This is an illustrative plan, not the university's official exam period.
            for (int d = 0; d < demoDays; d++) {
                LocalDate date = startDate.plusDays(2L * d);
                ds.append(date).append("\n");
                ts.append("D").append(d+1).append("A,").append(date).append(",09:00,10:00\n");
                ts.append("D").append(d+1).append("B,").append(date).append(",11:00,12:00\n");
            }
            dates.setText(ds.toString());
            slots.setText(ts.toString());
        });
        JButton generate = new JButton("Generate timetable"); locked.add(generate); generate.addActionListener(e -> { try { controller.generate(readConfig()); } catch (RuntimeException ex) { showMessages("Invalid planning configuration",List.of(String.valueOf(ex.getMessage()))); } });
        actions.add(example); actions.add(generate); p.add(actions,BorderLayout.SOUTH); return p;
    }
    private PlanningConfig readConfig() {
        List<LocalDate> ds = dates.getText().lines().map(String::trim).filter(s -> !s.isEmpty()).map(LocalDate::parse).toList();
        List<TimeSlot> ts = new ArrayList<>(); for (String line : slots.getText().lines().toList()) {
            if (line.isBlank()) continue; String[] s = line.split(",",-1); if (s.length != 4) throw new IllegalArgumentException("Expected slotId,date,start,end: " + line);
            ts.add(new TimeSlot(s[0],LocalDate.parse(s[1].trim()),LocalTime.parse(s[2].trim()),LocalTime.parse(s[3].trim())));
        }
        Integer[] n = new Integer[4]; for (int i=0;i<4;i++) if (!expected[i].getText().isBlank()) n[i] = Integer.valueOf(expected[i].getText().trim());
        return new PlanningConfig(ds,ts,new PlanningConfig.Counts(n[0],n[1],n[2],n[3]));
    }
    private JPanel timetablePanel() {
        JPanel p = new JPanel(new BorderLayout()); JPanel top = new JPanel(new FlowLayout(FlowLayout.LEFT));
        JComboBox<?>[] boxes = {dateFilter,studentFilter,courseFilter,roomFilter}; String[] labels={"Day","Student","Course","Room"};
        for(int i=0;i<boxes.length;i++){ top.add(new JLabel(labels[i]+":")); top.add(boxes[i]); boxes[i].addActionListener(e -> populateTimetable()); }
        JButton clear = new JButton("Clear filters"); clear.addActionListener(e -> { for(JComboBox<?> b:boxes) if (b.getItemCount()>0) b.setSelectedIndex(0); }); top.add(clear);
        p.add(top,BorderLayout.NORTH); JTable t = new JTable(timetableModel); t.setAutoCreateRowSorter(true); p.add(new JScrollPane(t),BorderLayout.CENTER); p.add(timetableStatus,BorderLayout.SOUTH); return p;
    }
    private JPanel helpPanel() {
        JTextArea help = new JTextArea("""
                EXAM SCHEDULER APPLICATION — HELP

                1. IMPORT
                Select the four instructor files directly:
                  Classrooms: descriptive header, then Classroom_01;40
                  Courses: descriptive header, then CourseCode_01
                  Students: descriptive header, then Std_ID_001
                  Attendance: course code followed by a bracketed list of quoted student IDs.
                Course titles and student names are not supplied in these files; IDs are displayed instead.

                Standard UTF-8 comma-separated CSV files are also supported with these headers:
                  Classrooms: roomId,capacity
                  Courses: courseId,title
                  Students: studentId,name
                  Attendance: studentId,courseId
                Column order is flexible. IDs must be unique; attendance pairs must reference existing records.
                Quoted fields and escaped double quotes are supported. Convert Excel workbooks to CSV first.
                A failed import leaves your previous dataset unchanged.

                2. DATA
                Use the tabs to search, add, edit or delete records. IDs are immutable during editing.
                Adding a course creates an exam. Confirm dependent deletions for students and courses.
                Edits invalidate the current schedule. Data is stored in memory during this session.

                3. GENERATE
                Enter the official exam dates and non-overlapping slots, one per line.
                Dates: YYYY-MM-DD. Slots: slotId,YYYY-MM-DD,HH:mm,HH:mm.
                Optional expected counts enforce the instructor's fixed quantities.
                The example button creates two slots per non-consecutive date, with enough slots
                for the current number of exams. These are demonstration dates, not official dates.
                Generate uses a background search. Cancel if the search is taking too long.

                4. HARD CONSTRAINTS
                A student can take at most two exams on any date, and none on consecutive calendar dates.
                No room may exceed capacity. A room or student cannot have overlapping exams.
                Every active exam is assigned to exactly one room and one slot.
                The program never relaxes constraints. Infeasible means exhaustive search found no solution;
                cancelled is not proof of infeasibility.

                5. TIMETABLE
                Filter by date, student, course or classroom. Selected filters combine with AND.
                Change data or planning details and generate again to obtain a current schedule.
                """); help.setEditable(false); help.setLineWrap(true); help.setWrapStyleWord(true); help.setCaretPosition(0); help.setBorder(BorderFactory.createEmptyBorder(12,12,12,12)); JPanel p = new JPanel(new BorderLayout()); p.add(new JScrollPane(help)); return p;
    }
    public void refreshData() {
        DatasetSnapshot d = controller.snapshot();
        for (JTable t : tables.values()) ((DefaultTableModel)t.getModel()).setRowCount(0);
        d.students().values().stream().sorted(Comparator.comparing(Student::studentId)).forEach(s -> addRow(EditCommand.Kind.STUDENT,s.studentId(),s.name()));
        d.courses().values().stream().sorted(Comparator.comparing(Course::courseId)).forEach(c -> addRow(EditCommand.Kind.COURSE,c.courseId(),c.title()));
        d.rooms().values().stream().sorted(Comparator.comparing(Classroom::roomId)).forEach(r -> addRow(EditCommand.Kind.CLASSROOM,r.roomId(),r.capacity()));
        d.enrollments().stream().sorted(Comparator.comparing(Enrollment::studentId).thenComparing(Enrollment::courseId)).forEach(e -> addRow(EditCommand.Kind.ENROLLMENT,e.studentId(),e.courseId()));
        d.exams().values().stream().sorted(Comparator.comparing(Exam::examId)).forEach(e -> addRow(EditCommand.Kind.EXAM,e.examId(),e.courseId()));
        counts.setText("Current dataset: " + d.rooms().size() + " rooms, " + d.courses().size() + " courses, " + d.students().size() + " students, " + d.exams().size() + " exams.");
    }
    private void addRow(EditCommand.Kind kind,Object... values) { ((DefaultTableModel)tables.get(kind).getModel()).addRow(values); }
    public void refreshSchedule() {
        updatingFilters=true; Schedule s = controller.currentSchedule(); DatasetSnapshot d = controller.snapshot();
        fill(studentFilter,d.students().keySet()); fill(courseFilter,d.courses().keySet()); fill(roomFilter,d.rooms().keySet());
        fill(dateFilter,s==null?List.of():s.config().dates().stream().map(LocalDate::toString).toList()); updatingFilters=false; populateTimetable();
    }
    private void fill(JComboBox<String> box,Collection<String> values) { box.removeAllItems(); box.addItem(null); box.setRenderer(new DefaultListCellRenderer(){ @Override public java.awt.Component getListCellRendererComponent(JList<?> l,Object v,int i,boolean sel,boolean focus){ return super.getListCellRendererComponent(l,v==null?"All":v,i,sel,focus); }}); values.stream().sorted().forEach(box::addItem); }
    private void populateTimetable() {
        if (updatingFilters) return; timetableModel.setRowCount(0); Schedule s=controller.currentSchedule();
        if (s==null) { timetableStatus.setText("No current schedule (generate after import or edit)."); return; }
        String date=(String)dateFilter.getSelectedItem(); ScheduleQuery q=new ScheduleQuery((String)studentFilter.getSelectedItem(),(String)courseFilter.getSelectedItem(),(String)roomFilter.getSelectedItem(),date==null?null:LocalDate.parse(date));
        for(Assignment a:controller.view(q)){ Exam ex=s.data().exams().get(a.examId()); Course c=s.data().courses().get(ex.courseId()); TimeSlot t=s.config().slot(a.slotId()); timetableModel.addRow(new Object[]{c.courseId(),c.title(),t.date(),t.start(),t.end(),a.roomId(),s.data().studentsFor(c.courseId()).size()}); }
        timetableStatus.setText("Current valid schedule — " + timetableModel.getRowCount() + " matching exams.");
    }
    public void showTimetable(){ tabs.setSelectedIndex(3); }
    public void status(String message){ status.setText(message); }
    public void setBusy(boolean busy){ for(JComponent c:locked)c.setEnabled(!busy); cancel.setEnabled(busy); progress.setIndeterminate(busy); progress.setVisible(busy); }
    public void showMessages(String title,List<String> messages){ JTextArea text=new JTextArea(String.join("\n",messages),10,58); text.setEditable(false); text.setLineWrap(true); text.setWrapStyleWord(true); text.setCaretPosition(0); JOptionPane.showMessageDialog(this,new JScrollPane(text),title,JOptionPane.INFORMATION_MESSAGE); }
    private static DefaultTableModel model(String... columns){return new DefaultTableModel(columns,0){ @Override public boolean isCellEditable(int r,int c){return false;} };}
    private static void put(JPanel p,java.awt.Component c,int x,int y,double weight){ GridBagConstraints g=new GridBagConstraints();g.gridx=x;g.gridy=y;g.weightx=weight;g.fill=weight>0?GridBagConstraints.HORIZONTAL:GridBagConstraints.NONE;g.anchor=GridBagConstraints.WEST;g.insets=new Insets(5,5,5,5);p.add(c,g); }
    private static DocumentListener listener(Runnable r){return new DocumentListener(){ public void insertUpdate(DocumentEvent e){r.run();} public void removeUpdate(DocumentEvent e){r.run();} public void changedUpdate(DocumentEvent e){r.run();} };}
}
