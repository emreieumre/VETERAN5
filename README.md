# Exam Scheduler Application

**SE302 – Software Engineering | Section 1, Team 1 (VETERAN5)**

The Exam Scheduler Application is a Java desktop application that automatically generates university exam timetables from classroom, course, student and enrollment data. It helps academic staff create feasible schedules within a specified number of days while preventing student conflicts and respecting classroom capacity.

[Source code](https://github.com/emreieumre/VETERAN5) · [Releases and installer downloads](https://github.com/emreieumre/VETERAN5/releases) · [Sample input data](https://github.com/emreieumre/VETERAN5/tree/main/sampleData)

## Contents

- [Main features](#main-features)
- [Installation and requirements](#installation-and-requirements)
- [Build and run from source](#build-and-run-from-source)
- [User guide](#user-guide)
- [Input data formats](#input-data-formats)
- [Scheduling rules](#scheduling-rules)
- [Software architecture](#software-architecture)
- [Testing](#testing)
- [Troubleshooting](#troubleshooting)

## Main features

- Import four CSV files containing classrooms and capacities, courses, students and attendance lists.
- View, search, add, update and delete dataset records using the Data tab.
- Generate a timetable by specifying the number of exam days.
- Automatically assign exams to suitable classrooms and time slots.
- Filter the timetable by student, course, classroom and day.
- View usage guidance and supported file formats from the Help menu.
- Cancel long-running operations and receive validation or scheduling error messages.

## Installation and requirements

For the packaged application, visit [GitHub Releases](https://github.com/emreieumre/VETERAN5/releases). Select the setup asset appropriate for your operating system, download it and open it to install the program. Follow the installation wizard and launch Exam Scheduler from its installed location. If no compatible installation asset is available, use the source-build instructions below.

Building from source requires:

- Java Development Kit (JDK) 17 or later.
- A desktop operating system with a graphical environment.
- Git (to clone the repository) or the source ZIP.
- IntelliJ IDEA is optional. No database, Maven or external Java libraries are required.

## Build and run from source

Clone the project:

```sh
git clone https://github.com/emreieumre/VETERAN5.git
cd VETERAN5
```

### macOS or Linux

```sh
mkdir -p build
javac --release 17 -encoding UTF-8 -d build src/*.java
java -cp build Main
```

### Windows PowerShell

```powershell
New-Item -ItemType Directory -Force build
javac --release 17 -encoding UTF-8 -d build (Get-ChildItem src -Filter *.java | ForEach-Object FullName)
java -cp build Main
```

### IntelliJ IDEA

1. Open the cloned project folder.
2. Set the project SDK to JDK 17 or newer.
3. Mark the `src` directory as **Sources Root**.
4. Open `Main.java` and run its main method.

## User guide

### 1. Import data

Open the **Import** tab. Use Browse to select the four matching files:

| Input | Description |
| --- | --- |
| Classrooms and capacities | Classroom identifiers and seating capacities |
| Courses | Course identifiers and, where provided, titles |
| Students | Student identifiers and, where provided, names |
| Attendance lists | Student registrations for each course |

Use **Import all four files**. The application checks the dataset before replacing existing data. The instructor's provided sample files are in the repository's [sampleData](https://github.com/emreieumre/VETERAN5/tree/main/sampleData) folder.

### 2. Manage data

Open **Data** to inspect imported classrooms, courses, students, enrollments and exams. Add, edit or delete records manually. Invalid modifications are rejected. Changes to the active dataset invalidate an existing timetable, so generate a new timetable after editing.

### 3. Generate a timetable

Open **Generate**, enter the number of exam days and select **Generate timetable**.

The application creates exactly the entered number of consecutive days, with four default exam periods per day:

| Time slot | Time |
| --- | --- |
| 1 | 09:00–10:00 |
| 2 | 11:00–12:00 |
| 3 | 13:00–14:00 |
| 4 | 15:00–16:00 |

These are implementation defaults, not official university exam hours. The imported quantities are fixed for each generation run. The solver does not extend the selected period or relax constraints. If a valid timetable cannot be found, the application reports the outcome.

### 4. View the timetable

The **Timetable** tab lists scheduled exams, courses, day numbers, time intervals and classrooms. Apply student, course, classroom or day filters to find specific exams.

### 5. Get help

Use the **Help** tab to review file formats, scheduling rules and instructions. Use **Cancel operation** when necessary to stop a long-running operation.

## Input data formats

The importer accepts the instructor's original data layouts as well as normalized UTF-8 CSV files.

| File | Normalized CSV headers |
| --- | --- |
| AllClassroomsAndTheirCapacities | `roomId,capacity` |
| AllCourses | `courseId,title` |
| AllStudents | `studentId,name` |
| AllAttendanceLists | `studentId,courseId` |

The original classroom file uses semicolon-separated identifiers and capacities. The original course and student files contain identifier lists. The attendance file consists of course identifiers followed by their student lists. When names or titles are absent, the corresponding identifiers are used for display.

## Scheduling rules

The generated timetable must satisfy the following requirements:

1. A student cannot have exams on two consecutive days.
2. A student can have at most two exams on the same day. Exactly two are allowed.
3. Assigned classrooms must have sufficient seating capacity.
4. A classroom cannot be occupied by overlapping exams.
5. A student cannot be assigned overlapping exams.
6. Each active exam must be scheduled once, using the imported data and selected planning period.

The scheduler uses constraint-based search with backtracking and checks the validity of a successful timetable. A cancellation is reported separately from infeasibility.

## Software architecture

The Java Swing interface is separated from data processing and schedule generation.

| Component | Responsibility |
| --- | --- |
| Main / MainWindow | Application entry point and graphical interface |
| AppController | Coordinates user actions, data management and generation |
| CsvReader / DataManager | Parses input files, validates records and applies edits |
| DatasetSnapshot | Immutable view of the imported dataset |
| PlanningConfig / TimeSlot | Defines days, time periods and planning quantities |
| ExamScheduler / ConstraintChecker | Generates assignments and enforces constraints |
| Schedule / ScheduleQuery | Stores, verifies and filters timetable results |
| Student / Course / Classroom / Exam / Enrollment | Represents the scheduling domain |

## Testing

The automated tests are located in the repository's [tests](https://github.com/emreieumre/VETERAN5/tree/main/tests) directory. They cover CSV import, manual editing, capacity checks, collisions, consecutive-day restrictions, daily exam limits, generation feasibility, filters and schedule verification.

From the repository root on macOS or Linux:

```sh
mkdir -p build
javac --release 17 -encoding UTF-8 -d build src/*.java tests/*.java
java -cp build RunAllTests
```

On Windows PowerShell:

```powershell
New-Item -ItemType Directory -Force build
javac --release 17 -encoding UTF-8 -d build (Get-ChildItem src,tests -Filter *.java | ForEach-Object FullName)
java -cp build RunAllTests
```

Keep the test fixtures in their original locations. The graphical smoke test requires a desktop display.

The recorded automated test run reported 64 passed checks across ConstraintCheckerTest, ExamSchedulerTest, DataManagerTest and ScheduleTest. With the instructor sample dataset (10 classrooms, 20 courses, 250 students and 800 enrollments), the tested implementation found a feasible timetable for 11 days and reported the 10-day case as infeasible.

## Troubleshooting

| Problem | Suggested action |
| --- | --- |
| CSV import fails | Confirm that all four files were selected in the correct order and use supported formats. |
| Invalid record | Check required identifiers, positive classroom capacity and enrollment references. |
| No feasible timetable | Increase the number of exam days or review the data and room capacities. |
| Timetable is no longer available after editing | Generate a new timetable using the updated dataset. |
| Java or javac is not recognized | Install a compatible JDK and configure the project's Java environment. |

## Project team

VETERAN5 — SE302, Section 1, Team 1.

GitHub contributors: [EfeDagli](https://github.com/EfeDagli), [efe-khrmn](https://github.com/efe-khrmn), [suatcankorkmaz](https://github.com/suatcankorkmaz), [umutEge51](https://github.com/umutEge51) and [emreieumre](https://github.com/emreieumre).
