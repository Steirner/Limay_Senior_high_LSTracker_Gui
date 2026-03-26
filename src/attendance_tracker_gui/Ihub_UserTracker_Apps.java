package attendance_tracker_gui;

import javax.swing.*;
import java.util.Date;
import javax.swing.table.DefaultTableModel;
import java.awt.*;
import java.awt.event.*;
import java.util.*;
import java.text.SimpleDateFormat;
import java.io.*;
import java.sql.*;
import java.net.*;
import javax.swing.text.*;

// ═══════════════════════════════════════════════════════════════════════════
// BLACK OVERLAY CLASS - Prevents using other applications
// ═══════════════════════════════════════════════════════════════════════════
class BlackOverlay extends JWindow {
    public BlackOverlay() {
        setAlwaysOnTop(true);
        setBackground(Color.BLACK);
        
        GraphicsEnvironment ge = GraphicsEnvironment.getLocalGraphicsEnvironment();
        GraphicsDevice gd = ge.getDefaultScreenDevice();
        
        if (gd.isFullScreenSupported()) {
            gd.setFullScreenWindow(this);
        } else {
            setSize(Toolkit.getDefaultToolkit().getScreenSize());
            setLocationRelativeTo(null);
        }
        
        setVisible(true);
    }
}

// ═══════════════════════════════════════════════════════════════════════════
// BACKGROUND PANEL CLASS
// ═══════════════════════════════════════════════════════════════════════════
class BackgroundPanel extends JPanel {
    protected Image backgroundImage;

    public BackgroundPanel(String imagePath) {
        if (imagePath != null) {
            try {
                // Try loading from classpath (JAR/Source) first
                java.net.URL imgURL = getClass().getResource(imagePath);
                if (imgURL != null) {
                    backgroundImage = new ImageIcon(imgURL).getImage();
                } else {
                    // Try loading from local file system
                    File imgFile = new File(imagePath);
                    if (imgFile.exists()) {
                        backgroundImage = new ImageIcon(imagePath).getImage();
                    }
                }
            } catch (Exception e) {
                System.out.println("Could not load background image: " + imagePath);
            }
        }
    }

    public BackgroundPanel() {
        this((String) null);
    }

    @Override
    protected void paintComponent(Graphics g) {
        super.paintComponent(g);
        if (backgroundImage != null) {
            Graphics2D g2d = (Graphics2D) g;
            g2d.setRenderingHint(RenderingHints.KEY_INTERPOLATION,
                    RenderingHints.VALUE_INTERPOLATION_BILINEAR);
            g2d.drawImage(backgroundImage, 0, 0, getWidth(), getHeight(), this);
        }
    }
}

// ═══════════════════════════════════════════════════════════════════════════
// MAIN APPLICATION CLASS
// ═══════════════════════════════════════════════════════════════════════════
public class Ihub_UserTracker_Apps {

    // Thread-safe student list
    private static final java.util.List<Student> students = Collections.synchronizedList(new ArrayList<>());

    // Global Text Color
    private static final Color TEXT_COLOR = new Color(11, 45, 114); // #0B2D72

    // Passwords
    private static final String ADMIN_PASSWORD = "admin123";
    private static final String TEACHER_PASSWORD = "teacher123";
    
    // Application state
    private static JFrame mainFrameRef;
    private static volatile String currentUser = "";
    private static volatile String userRole = "";
    private static int studentIdCounter = 1000;
    private static final Object idLock = new Object();

    // MySQL Configuration
    private static final String SERVER_IP = "localhost";
    private static final String DB_URL = "jdbc:mysql://" + SERVER_IP + ":3306/attendance_db?useSSL=false&serverTimezone=UTC&autoReconnect=true&maxReconnects=10";
    private static final String DB_USER = "root";
    private static final String DB_PASSWORD = "";

    private static volatile Connection connection = null;
    private static final Object connLock = new Object();

    // Computer identity
    private static String computerName = "";
    private static String computerIP = "";

    // Timers - Inactivity Timer
    private static javax.swing.Timer autoRefreshTimer = null;
    private static javax.swing.Timer autoSaveTimer = null;
    private static javax.swing.Timer connectionCheckTimer = null;
    private static javax.swing.Timer inactivityTimer = null;

    // App-only shutdown (not Windows)
    private static final boolean SHUTDOWN_APP_ONLY = true;
    private static final int INACTIVITY_TIMEOUT = 180000; // 3 minutes

    private static final String BACKGROUND_IMAGE = "limay_background.png";
    private static final String BACKUP_DIR = "backups/";

    // Offline mode support
    private static volatile boolean isConnected = false;
    private static volatile boolean isOfflineMode = false;
    private static JLabel connectionStatusLabel = null;

    // Black overlay reference
    private static BlackOverlay blackOverlay = null;

    private static final String[] TEACHER_NAMES = {
        "Prof. Maria Santos", "Prof. Juan Dela Cruz",
        "Prof. Ana Reyes", "Prof. Carlos Garcia",
        "Prof. Elena Villanueva", "Prof. Roberto Fernandez",
        "Prof. Sofia Martinez", "Prof. Miguel Lopez",
        "Prof. Patricia Aquino", "Prof. Daniel Pascual"
    };

    private static final Set<String> VALID_MONTHS = new HashSet<>(Arrays.asList(
            "january", "february", "march", "april", "may", "june",
            "july", "august", "september", "october", "november", "december"
    ));

    private static class LettersOnlyFilter extends DocumentFilter {
        @Override
        public void insertString(FilterBypass fb, int offset, String string, AttributeSet attr) throws BadLocationException {
            if (string != null && string.matches("[a-zA-Z\\s]+")) {
                super.insertString(fb, offset, string, attr);
            }
        }

        @Override
        public void replace(FilterBypass fb, int offset, int length, String text, AttributeSet attrs) throws BadLocationException {
            if (text == null || text.matches("[a-zA-Z\\s]*")) {
                super.replace(fb, offset, length, text, attrs);
            }
        }
    }

    private static class DigitsOnlyFilter extends DocumentFilter {
        @Override
        public void insertString(FilterBypass fb, int offset, String string, AttributeSet attr) throws BadLocationException {
            if (string != null && string.matches("\\d+")) {
                super.insertString(fb, offset, string, attr);
            }
        }

        @Override
        public void replace(FilterBypass fb, int offset, int length, String text, AttributeSet attrs) throws BadLocationException {
            if (text == null || text.matches("\\d*")) {
                super.replace(fb, offset, length, text, attrs);
            }
        }
    }

    // ═══════════════════════════════════════════════════════════════════════════
    //  MAIN METHOD
    // ═══════════════════════════════════════════════════════════════════════════
    public static void main(String[] args) {
        try {
            UIManager.setLookAndFeel(UIManager.getSystemLookAndFeelClassName());
        } catch (Exception e) {
            e.printStackTrace();
        }

        getComputerIdentification();
        initializeBackupDirectory();
        initializeDatabase();
        loadStudentsFromDatabase();
        startConnectionMonitoring();
        startAutoSaveTimer();

        // Create black overlay
        SwingUtilities.invokeLater(() -> {
            blackOverlay = new BlackOverlay();
        });

        // Start inactivity timer
        startInactivityTimer();

        SwingUtilities.invokeLater(Ihub_UserTracker_Apps::createAndShowMainMenu);
    }

    // ═══════════════════════════════════════════════════════════════════════════
    //  INACTIVITY TIMER METHODS
    // ═══════════════════════════════════════════════════════════════════════════
    private static void startInactivityTimer() {
        inactivityTimer = new javax.swing.Timer(INACTIVITY_TIMEOUT, e -> {
            System.out.println("Inactivity timeout - shutting down application");
            saveAllDataBeforeExit();
            shutdownApplication();
        });
        inactivityTimer.setRepeats(false);
        inactivityTimer.start();
    }

    private static void resetInactivityTimer() {
        if (inactivityTimer != null) {
            inactivityTimer.restart();
        }
    }

    // ═══════════════════════════════════════════════════════════════════════════
    //  SHUTDOWN APPLICATION AND WINDOWS
    // ═══════════════════════════════════════════════════════════════════════════
    private static void shutdownApplication() {
        System.out.println("Shutting down application and Windows...");
        
        saveAllDataBeforeExit();
        
        if (blackOverlay != null) {
            blackOverlay.dispose();
        }

        // Shutdown Windows
        try {
            Runtime.getRuntime().exec("shutdown -s -t 5");
        } catch (IOException e) {
            System.err.println("Failed to execute shutdown command: " + e.getMessage());
        }
        
        System.exit(0);
    }

    private static void saveAllDataBeforeExit() {
        autoSaveBackup();
        logActivity("EXIT", "Application closed",
                currentUser.isEmpty() ? "SYSTEM" : currentUser);
        
        if (!isOfflineMode) {
            updateConnectionStatus("OFFLINE",
                    currentUser.isEmpty() ? "SYSTEM" : currentUser);
        }

        if (autoRefreshTimer != null) autoRefreshTimer.stop();
        if (autoSaveTimer != null) autoSaveTimer.stop();
        if (connectionCheckTimer != null) connectionCheckTimer.stop();
        if (inactivityTimer != null) inactivityTimer.stop();

        synchronized (connLock) {
            try {
                if (connection != null && !connection.isClosed()) {
                    connection.close();
                }
            } catch (SQLException e) {
                e.printStackTrace();
            }
        }
    }

    // ═══════════════════════════════════════════════════════════════════════════
    //  COMPUTER IDENTIFICATION
    // ═══════════════════════════════════════════════════════════════════════════
    private static void getComputerIdentification() {
        try {
            InetAddress localHost = InetAddress.getLocalHost();
            computerName = localHost.getHostName();
            computerIP = localHost.getHostAddress();
            System.out.println("Computer: " + computerName + " (" + computerIP + ")");
        } catch (UnknownHostException e) {
            computerName = "Unknown";
            computerIP = "Unknown";
            e.printStackTrace();
        }
    }

    // ═══════════════════════════════════════════════════════════════════════════
    //  BACKUP DIRECTORY
    // ═══════════════════════════════════════════════════════════════════════════
    private static void initializeBackupDirectory() {
        File backupDir = new File(BACKUP_DIR);
        if (!backupDir.exists()) {
            if (backupDir.mkdirs()) {
                System.out.println("Backup directory created: " + BACKUP_DIR);
            } else {
                System.err.println("Could not create backup directory: " + BACKUP_DIR);
            }
        }
    }

    // ═══════════════════════════════════════════════════════════════════════════
    //  DATABASE INITIALIZATION WITH OFFLINE MODE SUPPORT
    // ═══════════════════════════════════════════════════════════════════════════
    private static void initializeDatabase() {
        synchronized (connLock) {
            try {
                Class.forName("com.mysql.cj.jdbc.Driver");
                connection = DriverManager.getConnection(DB_URL, DB_USER, DB_PASSWORD);

                String createStudents =
                        "CREATE TABLE IF NOT EXISTS students (" +
                        "  auto_id        INT AUTO_INCREMENT PRIMARY KEY," +
                        "  id             VARCHAR(10)  NOT NULL UNIQUE," +
                        "  name           VARCHAR(100) NOT NULL," +
                        "  age            INT          NOT NULL," +
                        "  section        VARCHAR(50)  NOT NULL," +
                        "  time_of_day    VARCHAR(20)  NOT NULL," +
                        "  date_time      VARCHAR(30)  NOT NULL," +
                        "  status         VARCHAR(20)  NOT NULL," +
                        "  submitted_by   VARCHAR(100) NOT NULL," +
                        "  date_submitted VARCHAR(50)  NOT NULL," +
                        "  computer_id    VARCHAR(100)," +
                        "  INDEX idx_date     (date_submitted)," +
                        "  INDEX idx_section  (section)," +
                        "  INDEX idx_status   (status)," +
                        "  INDEX idx_computer (computer_id)" +
                        ")";

                String createActivityLog =
                        "CREATE TABLE IF NOT EXISTS activity_log (" +
                        "  log_id           INT AUTO_INCREMENT PRIMARY KEY," +
                        "  computer_id      VARCHAR(100) NOT NULL," +
                        "  activity_type    VARCHAR(50)  NOT NULL," +
                        "  activity_details TEXT," +
                        "  user_name        VARCHAR(100)," +
                        "  timestamp        DATETIME     NOT NULL," +
                        "  INDEX idx_timestamp (timestamp)," +
                        "  INDEX idx_computer  (computer_id)" +
                        ")";

                String createConnectionStatus =
                        "CREATE TABLE IF NOT EXISTS connection_status (" +
                        "  computer_id   VARCHAR(100) PRIMARY KEY," +
                        "  computer_name VARCHAR(100)," +
                        "  last_seen     DATETIME     NOT NULL," +
                        "  status        VARCHAR(20)  NOT NULL," +
                        "  `current_user`  VARCHAR(100)," +
                        "  INDEX idx_last_seen (last_seen)" +
                        ")";

                try (Statement stmt = connection.createStatement()) {
                    stmt.executeUpdate(createStudents);
                    stmt.executeUpdate(createActivityLog);
                    stmt.executeUpdate(createConnectionStatus);
                }

                isConnected = true;
                isOfflineMode = false;
                System.out.println("Database connection successful!");
                logActivity("CONNECTION", "Database connected successfully", "SYSTEM");
                updateConnectionStatus("ONLINE", "SYSTEM");

            } catch (ClassNotFoundException e) {
                isConnected = false;
                isOfflineMode = true;
                System.err.println("MySQL JDBC Driver not found - running in OFFLINE mode");
                System.err.println("All data will be saved to local files only");
            } catch (SQLException e) {
                isConnected = false;
                isOfflineMode = true;
                System.err.println("Database unavailable - running in OFFLINE mode");
                System.err.println("All data will be saved to local files only");
            }
        }
    }

    // ═══════════════════════════════════════════════════════════════════════════
    //  DATABASE RECONNECTION
    // ═══════════════════════════════════════════════════════════════════════════
    private static void reconnectDatabase() {
        synchronized (connLock) {
            try {
                if (connection != null && !connection.isClosed()) {
                    connection.close();
                }
                connection = DriverManager.getConnection(DB_URL, DB_USER, DB_PASSWORD);
                isConnected = true;
                isOfflineMode = false;
                System.out.println("Database reconnected successfully!");
                updateConnectionStatusLabel("Connected", Color.GREEN);
                logActivity("RECONNECTION", "Database reconnected", "SYSTEM");
            } catch (SQLException e) {
                isConnected = false;
                isOfflineMode = true;
                System.err.println("Reconnection failed - staying in OFFLINE mode");
                updateConnectionStatusLabel("Offline Mode", Color.ORANGE);
            }
        }
    }

    // ═══════════════════════════════════════════════════════════════════════════
    //  CONNECTION MONITORING
    // ═══════════════════════════════════════════════════════════════════════════
    private static void startConnectionMonitoring() {
        connectionCheckTimer = new javax.swing.Timer(30000, e -> checkDatabaseConnection());
        connectionCheckTimer.start();
    }

    private static void checkDatabaseConnection() {
        new Thread(() -> {
            boolean isConnectedNow = false;
            synchronized (connLock) {
                try {
                    if (connection != null && !connection.isClosed() && connection.isValid(5)) {
                        isConnectedNow = true;
                    }
                } catch (SQLException e) {
                    isConnectedNow = false;
                }
            }

            boolean finalIsConnected = isConnectedNow;
            SwingUtilities.invokeLater(() -> {
                if (finalIsConnected) {
                    isConnected = true;
                    isOfflineMode = false;
                    updateConnectionStatusLabel("Connected", Color.GREEN);
                    updateConnectionStatus("ONLINE", currentUser.isEmpty() ? "SYSTEM" : currentUser);
                } else {
                    isConnected = false;
                    isOfflineMode = true;
                    updateConnectionStatusLabel("Offline Mode", Color.ORANGE);
                    // Don't reconnect here to avoid infinite loops/blocking, handled by separate logic or user action if needed
                }
            });
        }).start();
    }

    // ═══════════════════════════════════════════════════════════════════════════
    //  AUTO-SAVE WITH NEW FILE NAMING FORMAT
    //  Format: User_Tracker_DD_Month_YYYY_HHMMSS.txt and .csv
    // ═══════════════════════════════════════════════════════════════════════════
    private static void startAutoSaveTimer() {
        autoSaveTimer = new javax.swing.Timer(60000, e -> autoSaveBackup());
        autoSaveTimer.start();
    }

    private static void autoSaveBackup() {
        SimpleDateFormat sdf = new SimpleDateFormat("dd_MMMM_yyyy_HHmmss");
        String timestamp = sdf.format(new Date());
        String filenameTxt = BACKUP_DIR + "User_Tracker_" + timestamp + ".txt";
        String filenameCsv = BACKUP_DIR + "User_Tracker_" + timestamp + ".csv";

        // Save TXT file
        try (FileWriter writer = new FileWriter(filenameTxt)) {
            writer.write("==============================================\n");
            writer.write("   AUTOMATIC BACKUP - ATTENDANCE SYSTEM\n");
            writer.write("==============================================\n");
            writer.write("Backup Time: " + new SimpleDateFormat("dd MMMM yyyy HH:mm:ss").format(new Date()) + "\n");
            writer.write("Computer: " + computerName + " (" + computerIP + ")\n");
            writer.write("Total Students: " + students.size() + "\n");
            writer.write("Mode: " + (isOfflineMode ? "OFFLINE" : "ONLINE") + "\n");
            writer.write("==============================================\n\n");

            java.util.List<Student> snapshot;
            synchronized (students) {
                snapshot = new ArrayList<>(students);
            }

            for (Student s : snapshot) {
                writer.write("ID: " + s.getId() + "\n");
                writer.write("Name: " + s.getName() + "\n");
                writer.write("Age: " + s.getAge() + "\n");
                writer.write("Section: " + s.getSection() + "\n");
                writer.write("Status: " + s.getStatus() + "\n");
                writer.write("Date Submitted: " + s.getDateSubmitted() + "\n");
                writer.write("Time: " + s.getTimeOfDay() + "\n");
                writer.write("Submitted By: " + s.getSubmittedBy() + "\n");
                writer.write("Computer: " + s.getComputerId() + "\n");
                writer.write("----------------------------------------------\n");
            }

            System.out.println("Auto-save TXT backup created: " + filenameTxt);
        } catch (IOException e) {
            System.err.println("Auto-save TXT backup failed: " + e.getMessage());
        }

        // Save CSV file
        try (FileWriter writer = new FileWriter(filenameCsv)) {
            writer.write("ID,Name,Age,Section,Date Submitted,Time,Status,Submitted By,Computer\n");
            
            java.util.List<Student> snapshot;
            synchronized (students) {
                snapshot = new ArrayList<>(students);
            }
            
            for (Student s : snapshot) {
                writer.write(
                        csvQuote(s.getId()) + "," +
                        csvQuote(s.getName()) + "," +
                        csvQuote(String.valueOf(s.getAge())) + "," +
                        csvQuote(s.getSection()) + "," +
                        csvQuote(s.getDateSubmitted()) + "," +
                        csvQuote(s.getTimeOfDay()) + "," +
                        csvQuote(s.getStatus()) + "," +
                        csvQuote(s.getSubmittedBy()) + "," +
                        csvQuote(s.getComputerId()) + "\n");
            }
            
            System.out.println("Auto-save CSV backup created: " + filenameCsv);
        } catch (IOException e) {
            System.err.println("Auto-save CSV backup failed: " + e.getMessage());
        }

        cleanOldBackups();
    }

    private static void cleanOldBackups() {
        File backupDir = new File(BACKUP_DIR);
        File[] files = backupDir.listFiles((dir, name) -> 
            name.startsWith("User_Tracker_") && (name.endsWith(".txt") || name.endsWith(".csv")));
        if (files != null && files.length > 20) {
            Arrays.sort(files, Comparator.comparingLong(File::lastModified));
            for (int i = 0; i < files.length - 20; i++) {
                files[i].delete();
            }
        }
    }

    // ═══════════════════════════════════════════════════════════════════════════
    //  ACTIVITY LOGGING WITH OFFLINE MODE SUPPORT
    // ═══════════════════════════════════════════════════════════════════════════
    private static void logActivity(String activityType, String details, String userName) {
        if (isOfflineMode) {
            System.out.println("Offline mode - activity logged locally only: " + activityType);
            return;
        }
        
        synchronized (connLock) {
            if (connection == null) {
                return;
            }
            String sql = "INSERT INTO activity_log " +
                    "(computer_id, activity_type, activity_details, user_name, timestamp) " +
                    "VALUES (?, ?, ?, ?, NOW())";
            try (PreparedStatement ps = connection.prepareStatement(sql)) {
                ps.setString(1, computerName + " (" + computerIP + ")");
                ps.setString(2, activityType);
                ps.setString(3, details);
                ps.setString(4, userName);
                ps.executeUpdate();
            } catch (SQLException e) {
                System.err.println("Activity log failed: " + e.getMessage());
            }
        }
    }

    // ═══════════════════════════════════════════════════════════════════════════
    //  CONNECTION STATUS UPDATE
    // ═══════════════════════════════════════════════════════════════════════════
    private static void updateConnectionStatus(String status, String currentUserName) {
        if (isOfflineMode) {
            return;
        }
        
        synchronized (connLock) {
            if (connection == null) {
                return;
            }
            String sql =
                    "INSERT INTO connection_status " +
                    "(computer_id, computer_name, last_seen, status, `current_user`) " +
                    "VALUES (?, ?, NOW(), ?, ?) " +
                    "ON DUPLICATE KEY UPDATE last_seen=NOW(), status=VALUES(status), `current_user`=VALUES(`current_user`)";
            try (PreparedStatement ps = connection.prepareStatement(sql)) {
                String compId = computerName + " (" + computerIP + ")";
                ps.setString(1, compId);
                ps.setString(2, computerName);
                ps.setString(3, status);
                ps.setString(4, currentUserName);
                ps.executeUpdate();
            } catch (SQLException e) {
                System.err.println("Connection status update failed: " + e.getMessage());
            }
        }
    }

    private static void updateConnectionStatusLabel(String status, Color color) {
        if (connectionStatusLabel != null) {
            SwingUtilities.invokeLater(() -> {
                connectionStatusLabel.setText("Database: " + status);
                connectionStatusLabel.setForeground(color);
            });
        }
    }

    // ═══════════════════════════════════════════════════════════════════════════
    //  LOAD STUDENTS FROM DATABASE
    // ═══════════════════════════════════════════════════════════════════════════
    private static void loadStudentsFromDatabase() {
        if (isOfflineMode) {
            System.out.println("Offline mode - cannot load from database");
            return;
        }
        
        synchronized (connLock) {
            if (connection == null) {
                return;
            }
            try (Statement stmt = connection.createStatement();
                 ResultSet rs = stmt.executeQuery("SELECT * FROM students ORDER BY auto_id")) {

                java.util.List<Student> temp = new ArrayList<>();
                int maxId = 999;

                while (rs.next()) {
                    temp.add(new Student(
                            rs.getString("id"),
                            rs.getString("name"),
                            rs.getInt("age"),
                            rs.getString("section"),
                            rs.getString("time_of_day"),
                            rs.getString("date_time"),
                            rs.getString("status"),
                            rs.getString("submitted_by"),
                            rs.getString("date_submitted"),
                            rs.getString("computer_id")
                    ));
                    try {
                        int cur = Integer.parseInt(rs.getString("id"));
                        if (cur > maxId) {
                            maxId = cur;
                        }
                    } catch (NumberFormatException ignored) { }
                }

                synchronized (students) {
                    students.clear();
                    students.addAll(temp);
                }
                synchronized (idLock) {
                    studentIdCounter = maxId + 1;
                }

                System.out.println("Loaded " + temp.size() + " students from database");
            } catch (SQLException e) {
                System.err.println("Error loading data: " + e.getMessage());
                isOfflineMode = true;
            }
        }
    }

    // ═══════════════════════════════════════════════════════════════════════════
    //  SAVE STUDENT TO DATABASE WITH OFFLINE MODE SUPPORT
    // ═══════════════════════════════════════════════════════════════════════════
    private static void saveStudentToDatabase(Student student) {
        if (isOfflineMode) {
            System.out.println("Offline mode - student saved locally only: " + student.getId());
            return;
        }
        
        synchronized (connLock) {
            if (connection == null) {
                return;
            }
            String sql =
                    "INSERT INTO students " +
                    "(id, name, age, section, time_of_day, date_time, status, " +
                    " submitted_by, date_submitted, computer_id) " +
                    "VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?)";
            try (PreparedStatement ps = connection.prepareStatement(sql)) {
                ps.setString(1, student.getId());
                ps.setString(2, student.getName());
                ps.setInt(3, student.getAge());
                ps.setString(4, student.getSection());
                ps.setString(5, student.getTimeOfDay());
                ps.setString(6, student.getDateTime());
                ps.setString(7, student.getStatus());
                ps.setString(8, student.getSubmittedBy());
                ps.setString(9, student.getDateSubmitted());
                ps.setString(10, student.getComputerId());
                ps.executeUpdate();
                System.out.println("Student saved to database: " + student.getId());
                logActivity("SUBMISSION",
                        "Student " + student.getName() + " (ID: " + student.getId() + ") submitted",
                        student.getSubmittedBy());
            } catch (SQLException e) {
                System.err.println("Error saving student to database: " + e.getMessage());
            }
        }
    }

    private static void updateStudentInDatabase(Student student) {
        if (isOfflineMode) {
            System.out.println("Offline mode - update saved locally only");
            return;
        }
        
        synchronized (connLock) {
            if (connection == null) {
                return;
            }
            String sql =
                    "UPDATE students SET name=?, age=?, section=?, time_of_day=?, " +
                    "date_time=?, status=?, submitted_by=?, date_submitted=?, computer_id=? " +
                    "WHERE id=?";
            try (PreparedStatement ps = connection.prepareStatement(sql)) {
                ps.setString(1, student.getName());
                ps.setInt(2, student.getAge());
                ps.setString(3, student.getSection());
                ps.setString(4, student.getTimeOfDay());
                ps.setString(5, student.getDateTime());
                ps.setString(6, student.getStatus());
                ps.setString(7, student.getSubmittedBy());
                ps.setString(8, student.getDateSubmitted());
                ps.setString(9, student.getComputerId());
                ps.setString(10, student.getId());
                ps.executeUpdate();
                System.out.println("Student updated in database: " + student.getId());
                logActivity("UPDATE",
                        "Student " + student.getName() + " (ID: " + student.getId() + ") updated",
                        currentUser);
            } catch (SQLException e) {
                System.err.println("Error updating student: " + e.getMessage());
            }
        }
    }

    private static void deleteStudentFromDatabase(String studentId) {
        if (isOfflineMode) {
            System.out.println("Offline mode - deletion saved locally only");
            return;
        }
        
        synchronized (connLock) {
            if (connection == null) {
                return;
            }
            try (PreparedStatement ps = connection.prepareStatement("DELETE FROM students WHERE id=?")) {
                ps.setString(1, studentId);
                ps.executeUpdate();
                System.out.println("Student deleted from database: " + studentId);
                logActivity("DELETE", "Student ID: " + studentId + " deleted", currentUser);
            } catch (SQLException e) {
                System.err.println("Error deleting student: " + e.getMessage());
            }
        }
    }

    // ═══════════════════════════════════════════════════════════════════════════
    //  MAIN MENU
    // ═══════════════════════════════════════════════════════════════════════════
    private static void createAndShowMainMenu() {
        JFrame mainFrame = new JFrame("Limay Senior High School - Information Hub [" + computerName + "]");
        mainFrame.setDefaultCloseOperation(JFrame.DO_NOTHING_ON_CLOSE);
        
        // Make full screen
        Dimension screenSize = Toolkit.getDefaultToolkit().getScreenSize();
        mainFrame.setSize(screenSize);
        mainFrame.setLocationRelativeTo(null);
        mainFrame.setResizable(false);
        mainFrame.setUndecorated(true);
        mainFrame.setAlwaysOnTop(true);

        mainFrame.addWindowListener(new WindowAdapter() {
            @Override
            public void windowClosing(WindowEvent e) {
                // Do nothing - prevents closing
            }
        });

        // Reset inactivity timer on mouse activity
        mainFrame.addMouseListener(new MouseAdapter() {
            @Override
            public void mouseClicked(MouseEvent e) {
                resetInactivityTimer();
            }
        });

        mainFrameRef = mainFrame;

        BackgroundPanel panel = new BackgroundPanel(BACKGROUND_IMAGE) {
            @Override
            protected void paintComponent(Graphics g) {
                super.paintComponent(g);
                if (backgroundImage == null) {
                    Graphics2D g2d = (Graphics2D) g;
                    g2d.setPaint(new GradientPaint(
                            0, 0, new Color(220, 220, 220),
                            0, getHeight(), new Color(180, 180, 180)));
                    g2d.fillRect(0, 0, getWidth(), getHeight());
                }
            }
        };
        panel.setLayout(new BorderLayout());
        panel.setOpaque(false);
        panel.setBorder(BorderFactory.createLineBorder(new Color(0, 51, 102), 3));

        // Header
        JPanel headerPanel = new JPanel();
        headerPanel.setLayout(new BoxLayout(headerPanel, BoxLayout.Y_AXIS));
        headerPanel.setOpaque(false);
        headerPanel.setBorder(BorderFactory.createEmptyBorder(30, 20, 10, 20));

        JLabel titleLabel = new JLabel("INFORMATION HUB", JLabel.CENTER);
        titleLabel.setFont(new Font("Arial", Font.BOLD, 48)); // Increased for full screen
        titleLabel.setForeground(new Color(255, 140, 0)); // Bright Orange for visibility
        titleLabel.setAlignmentX(Component.CENTER_ALIGNMENT);

        JLabel computerLabel = new JLabel("Computer: " + computerName + " (" + computerIP + ")", JLabel.CENTER);
        computerLabel.setFont(new Font("Arial", Font.PLAIN, 16)); // Increased
        computerLabel.setForeground(Color.WHITE); // White for visibility
        computerLabel.setAlignmentX(Component.CENTER_ALIGNMENT);

        connectionStatusLabel = new JLabel("Database: Checking...", JLabel.CENTER);
        connectionStatusLabel.setFont(new Font("Arial", Font.BOLD, 16)); // Increased
        connectionStatusLabel.setForeground(Color.ORANGE);
        connectionStatusLabel.setAlignmentX(Component.CENTER_ALIGNMENT);

        headerPanel.add(titleLabel);
        headerPanel.add(Box.createRigidArea(new Dimension(0, 5)));
        headerPanel.add(computerLabel);
        headerPanel.add(Box.createRigidArea(new Dimension(0, 5)));
        headerPanel.add(connectionStatusLabel);

        panel.add(headerPanel, BorderLayout.NORTH);

        // Center buttons
        JPanel centerPanel = new JPanel(new GridBagLayout());
        centerPanel.setOpaque(false);
        centerPanel.setBorder(BorderFactory.createEmptyBorder(20, 50, 20, 50));

        GridBagConstraints gbc = new GridBagConstraints();
        gbc.gridx = 0;
        gbc.insets = new Insets(15, 0, 15, 0);
        gbc.fill = GridBagConstraints.HORIZONTAL;

        JButton adminButton = createMenuButton("ADMIN");
        JButton teacherButton = createMenuButton("TEACHER");
        JButton studentButton = createMenuButton("STUDENT");
        JButton aboutButton = createMenuButton("ABOUT");
        JButton exitButton = createMenuButton("EXIT APP");

        gbc.gridy = 0;
        centerPanel.add(adminButton, gbc);
        gbc.gridy = 1;
        centerPanel.add(teacherButton, gbc);
        gbc.gridy = 2;
        centerPanel.add(studentButton, gbc);
        gbc.gridy = 3;
        centerPanel.add(aboutButton, gbc);
        gbc.gridy = 4;
        centerPanel.add(exitButton, gbc);

        panel.add(centerPanel, BorderLayout.CENTER);

        // Footer
        JPanel footerPanel = new JPanel(new FlowLayout(FlowLayout.CENTER));
        footerPanel.setOpaque(false);
        footerPanel.setBorder(BorderFactory.createEmptyBorder(10, 0, 10, 0));
        JLabel infoLabel = new JLabel("24/7 Monitoring Active • Auto-Save Enabled • " + 
            (isOfflineMode ? "OFFLINE MODE" : "ONLINE MODE"));
        infoLabel.setForeground(Color.WHITE); // White for better visibility
        infoLabel.setFont(new Font("Arial", Font.ITALIC, 14)); // Increased font size
        footerPanel.add(infoLabel);
        panel.add(footerPanel, BorderLayout.SOUTH);

        // Button actions
        studentButton.addActionListener(e -> {
            resetInactivityTimer();
            logActivity("NAVIGATION", "Opened Student Panel", "Student");
            mainFrame.setVisible(false);
            showStudentPanel(mainFrame);
        });

        aboutButton.addActionListener(e -> {
            resetInactivityTimer();
            showAboutPanel(mainFrame);
        });

        teacherButton.addActionListener(e -> {
            resetInactivityTimer();
            JPasswordField passwordField = new JPasswordField();
            JComboBox<String> teacherComboBox = new JComboBox<>(TEACHER_NAMES);
            Object[] message = {"Select Teacher:", teacherComboBox,
                "Enter teacher password:", passwordField};
            int option = JOptionPane.showConfirmDialog(mainFrame, message,
                    "Teacher Authentication", JOptionPane.OK_CANCEL_OPTION,
                    JOptionPane.QUESTION_MESSAGE);
            if (option == JOptionPane.OK_OPTION) {
                String password = new String(passwordField.getPassword());
                String teacher = (String) teacherComboBox.getSelectedItem();
                if (password.equals(TEACHER_PASSWORD)) {
                    currentUser = teacher;
                    userRole = "TEACHER";
                    logActivity("LOGIN", "Teacher logged in: " + teacher, teacher);
                    updateConnectionStatus("ONLINE", teacher);
                    mainFrame.setVisible(false);
                    showTeacherPanel(mainFrame);
                } else {
                    logActivity("LOGIN_FAILED", "Failed teacher login attempt", teacher);
                    JOptionPane.showMessageDialog(mainFrame,
                            "Incorrect password!", "Authentication Failed", JOptionPane.ERROR_MESSAGE);
                }
            }
        });

        adminButton.addActionListener(e -> {
            resetInactivityTimer();
            JPasswordField passwordField = new JPasswordField();
            JComboBox<String> teacherComboBox = new JComboBox<>(TEACHER_NAMES);
            Object[] message = {"Select Teacher:", teacherComboBox,
                "Enter admin password:", passwordField};
            int option = JOptionPane.showConfirmDialog(mainFrame, message,
                    "Admin Authentication", JOptionPane.OK_CANCEL_OPTION,
                    JOptionPane.QUESTION_MESSAGE);
            if (option == JOptionPane.OK_OPTION) {
                String password = new String(passwordField.getPassword());
                String teacher = (String) teacherComboBox.getSelectedItem();
                if (password.equals(ADMIN_PASSWORD)) {
                    currentUser = teacher;
                    userRole = "ADMIN";
                    logActivity("LOGIN", "Admin logged in: " + teacher, teacher);
                    updateConnectionStatus("ONLINE", teacher);
                    mainFrame.setVisible(false);
                    showAdminPanel(mainFrame);
                } else {
                    logActivity("LOGIN_FAILED", "Failed admin login attempt", teacher);
                    JOptionPane.showMessageDialog(mainFrame,
                            "Incorrect password!", "Authentication Failed", JOptionPane.ERROR_MESSAGE);
                }
            }
        });

        exitButton.addActionListener(e -> {
            resetInactivityTimer();
            int confirm = JOptionPane.showConfirmDialog(mainFrame,
                    "Are you sure you want to exit the application?",
                    "Exit Confirmation", JOptionPane.YES_NO_OPTION);
            if (confirm == JOptionPane.YES_OPTION) {
                shutdownApplication();
            }
        });

        mainFrame.add(panel);
        mainFrame.setVisible(true);
        checkDatabaseConnection();
    }

    private static JButton createMenuButton(String text) {
        JButton button = new JButton(text);
        button.setFont(new Font("Arial", Font.BOLD, 20)); // Medium font
        button.setBackground(new Color(230, 230, 230));
        button.setForeground(TEXT_COLOR);
        button.setFocusPainted(false);
        button.setPreferredSize(new Dimension(250, 50)); // Medium size
        button.setBorder(BorderFactory.createLineBorder(TEXT_COLOR, 2));
        button.addMouseListener(new MouseAdapter() {
            @Override
            public void mouseEntered(MouseEvent e) {
                button.setBackground(new Color(210, 210, 210));
            }

            @Override
            public void mouseExited(MouseEvent e) {
                button.setBackground(new Color(230, 230, 230));
            }
        });
        return button;
    }

    // ═══════════════════════════════════════════════════════════════════════════
    //  ABOUT PANEL
    // ═══════════════════════════════════════════════════════════════════════════
    private static void showAboutPanel(JFrame parent) {
        JDialog dialog = new JDialog(parent, "About", true);
        dialog.setSize(400, 400);
        dialog.setLocationRelativeTo(parent);
        dialog.setResizable(false);

        JPanel panel = new JPanel();
        panel.setLayout(new BoxLayout(panel, BoxLayout.Y_AXIS));
        panel.setBorder(BorderFactory.createEmptyBorder(20, 20, 20, 20));
        panel.setBackground(new Color(240, 240, 240));

        JLabel titleLabel = new JLabel("Attendance Tracker System");
        titleLabel.setFont(new Font("Arial", Font.BOLD, 18));
        titleLabel.setForeground(TEXT_COLOR);
        titleLabel.setAlignmentX(Component.CENTER_ALIGNMENT);

        JLabel createdByLabel = new JLabel("Created By: Matthew Alegre");
        createdByLabel.setFont(new Font("Arial", Font.BOLD, 14));
        createdByLabel.setForeground(TEXT_COLOR);
        createdByLabel.setAlignmentX(Component.CENTER_ALIGNMENT);

        JLabel schoolLabel = new JLabel("Limay Polytechnic College OJT");
        schoolLabel.setFont(new Font("Arial", Font.PLAIN, 14));
        schoolLabel.setForeground(TEXT_COLOR);
        schoolLabel.setAlignmentX(Component.CENTER_ALIGNMENT);

        panel.add(titleLabel);
        panel.add(Box.createRigidArea(new Dimension(0, 10)));
        panel.add(createdByLabel);
        panel.add(schoolLabel);
        panel.add(Box.createRigidArea(new Dimension(0, 20)));

        // Random names section as requested
        JPanel namesPanel = new JPanel(new GridLayout(4, 1, 5, 5));
        namesPanel.setBackground(new Color(240, 240, 240));
        namesPanel.setBorder(BorderFactory.createTitledBorder("Act-2A and B"));
        
        String[] randomNames = {"Juan Dela Cruz (Act-2A)", "Maria Clara (Act-2B)", "Jose Rizal (Act-2A)", "Andres Bonifacio (Act-2B)"}; 
        for (String name : randomNames) {
            JLabel lbl = new JLabel(name, JLabel.CENTER);
            lbl.setForeground(TEXT_COLOR);
            namesPanel.add(lbl);
        }
        namesPanel.setAlignmentX(Component.CENTER_ALIGNMENT);
        panel.add(namesPanel);

        JButton closeBtn = new JButton("Close");
        styleButton(closeBtn);
        closeBtn.setAlignmentX(Component.CENTER_ALIGNMENT);
        closeBtn.addActionListener(e -> dialog.dispose());

        panel.add(Box.createRigidArea(new Dimension(0, 20)));
        panel.add(closeBtn);

        dialog.add(panel);
        dialog.setVisible(true);
    }

    // ═══════════════════════════════════════════════════════════════════════════
    //  STUDENT PANEL WITH NEW FEATURES
    //  - Current date display
    //  - App closes after submission (NOT Windows)
    //  - PC can be used normally after submission
    // ═══════════════════════════════════════════════════════════════════════════
    private static void showStudentPanel(JFrame mainFrame) {
        JFrame studentFrame = new JFrame("Student Application Form [" + computerName + "]");
        
        // Make full screen
        Dimension screenSize = Toolkit.getDefaultToolkit().getScreenSize();
        studentFrame.setSize(screenSize);
        studentFrame.setLocationRelativeTo(null);
        studentFrame.setDefaultCloseOperation(JFrame.DO_NOTHING_ON_CLOSE);
        studentFrame.setResizable(false);
        studentFrame.setUndecorated(true);
        studentFrame.setAlwaysOnTop(true);

        studentFrame.addWindowListener(new WindowAdapter() {
            @Override
            public void windowClosing(WindowEvent e) {
                // Do nothing - prevents closing
            }
        });

        studentFrame.addMouseListener(new MouseAdapter() {
            @Override
            public void mouseClicked(MouseEvent e) {
                resetInactivityTimer();
            }
        });

        BackgroundPanel panel = new BackgroundPanel(BACKGROUND_IMAGE);
        panel.setBackground(new Color(240, 240, 240)); // Clean gray background as requested
        panel.setLayout(new BorderLayout());
        panel.setOpaque(true); // Ensure background color shows if image is missing
        panel.setBorder(BorderFactory.createLineBorder(new Color(0, 51, 102), 3));

        JLabel titleLabel = new JLabel("Student Application Form", JLabel.CENTER);
        titleLabel.setFont(new Font("Arial", Font.BOLD, 36)); // Increased for full screen
        titleLabel.setForeground(Color.WHITE); // Changed to white for better visibility
        titleLabel.setBorder(BorderFactory.createEmptyBorder(15, 0, 15, 0));
        panel.add(titleLabel, BorderLayout.NORTH);

        JPanel formPanel = new JPanel(new GridLayout(8, 2, 10, 10));
        formPanel.setBorder(BorderFactory.createEmptyBorder(20, 50, 20, 50));
        formPanel.setOpaque(false);

        JLabel idValueLabel = new JLabel(String.valueOf(studentIdCounter));
        idValueLabel.setFont(new Font("Arial", Font.BOLD, 18)); // Increased
        idValueLabel.setForeground(Color.WHITE); // White for better visibility

        JTextField nameField = newWhiteTextField(20);
        JTextField ageField = newWhiteTextField(5);
        JTextField sectionField = newWhiteTextField(10);
        JTextField dayField = newWhiteTextField(5);
        JTextField monthField = newWhiteTextField(10);
        JTextField yearField = newWhiteTextField(10);

        ((AbstractDocument) nameField.getDocument()).setDocumentFilter(new LettersOnlyFilter());
        ((AbstractDocument) ageField.getDocument()).setDocumentFilter(new DigitsOnlyFilter());

        Calendar cal = Calendar.getInstance();
        dayField.setText(String.valueOf(cal.get(Calendar.DAY_OF_MONTH)));
        monthField.setText(new SimpleDateFormat("MMMM").format(cal.getTime()));
        yearField.setText(String.valueOf(cal.get(Calendar.YEAR)));

        // Make date fields non-editable as requested
        dayField.setEditable(false);
        monthField.setEditable(false);
        yearField.setEditable(false);

        JLabel idLabel = new JLabel("ID Number:");
        idLabel.setFont(new Font("Arial", Font.BOLD, 18)); // Increased
        idLabel.setForeground(Color.WHITE); // White for better visibility
        formPanel.add(idLabel);
        formPanel.add(idValueLabel);
        JLabel nameLabel = new JLabel("Name:");
        nameLabel.setFont(new Font("Arial", Font.BOLD, 18)); // Increased
        nameLabel.setForeground(Color.WHITE); // White for better visibility
        formPanel.add(nameLabel);
        formPanel.add(nameField);
        JLabel ageLabel = new JLabel("Age:");
        ageLabel.setFont(new Font("Arial", Font.BOLD, 18)); // Increased
        ageLabel.setForeground(Color.WHITE); // White for better visibility
        formPanel.add(ageLabel);
        formPanel.add(ageField);
        JLabel sectionLabel = new JLabel("Section:");
        sectionLabel.setFont(new Font("Arial", Font.BOLD, 18)); // Increased
        sectionLabel.setForeground(Color.WHITE); // White for better visibility
        formPanel.add(sectionLabel);
        formPanel.add(sectionField);
        JLabel dayLabel = new JLabel("Day:");
        dayLabel.setFont(new Font("Arial", Font.BOLD, 18)); // Increased
        dayLabel.setForeground(Color.WHITE); // White for better visibility
        formPanel.add(dayLabel);
        formPanel.add(dayField);
        JLabel monthLabel = new JLabel("Month:");
        monthLabel.setFont(new Font("Arial", Font.BOLD, 18)); // Increased
        monthLabel.setForeground(Color.WHITE); // White for better visibility
        formPanel.add(monthLabel);
        formPanel.add(monthField);
        JLabel yearLabel = new JLabel("Year:");
        yearLabel.setFont(new Font("Arial", Font.BOLD, 18)); // Increased
        yearLabel.setForeground(Color.WHITE); // White for better visibility
        formPanel.add(yearLabel);
        formPanel.add(yearField);

        // Display current date
        JLabel currentDateLabel = new JLabel("Current Date: " + 
            new SimpleDateFormat("dd MMMM yyyy").format(new Date()));
        currentDateLabel.setFont(new Font("Arial", Font.BOLD, 16)); // Increased
        currentDateLabel.setForeground(new Color(70, 130, 180));
        formPanel.add(new JLabel(""));
        formPanel.add(currentDateLabel);

        panel.add(formPanel, BorderLayout.CENTER);

        JPanel buttonPanel = new JPanel();
        buttonPanel.setOpaque(false);
        buttonPanel.setBorder(BorderFactory.createEmptyBorder(0, 0, 20, 0));

        JButton submitButton = new JButton("Submit Attendance");
        styleButton(submitButton);
        submitButton.setBackground(new Color(46, 125, 50)); // Keep green for submit
        submitButton.setForeground(Color.WHITE);

        JButton backButton = new JButton("Back to Menu");
        styleButton(backButton);

        buttonPanel.add(submitButton);
        buttonPanel.add(backButton);
        panel.add(buttonPanel, BorderLayout.SOUTH);

        submitButton.addActionListener(e -> {
            resetInactivityTimer();
            
            if (nameField.getText().trim().isEmpty() ||
                    ageField.getText().trim().isEmpty() ||
                    sectionField.getText().trim().isEmpty() ||
                    dayField.getText().trim().isEmpty() ||
                    monthField.getText().trim().isEmpty() ||
                    yearField.getText().trim().isEmpty()) {
                JOptionPane.showMessageDialog(studentFrame,
                        "Please fill in all fields!", "Input Error", JOptionPane.ERROR_MESSAGE);
                return;
            }
            if (!nameField.getText().trim().matches("[a-zA-Z\\s]+")) {
                JOptionPane.showMessageDialog(studentFrame,
                        "Name must contain letters only!", "Input Error", JOptionPane.ERROR_MESSAGE);
                return;
            }
            int age;
            try {
                age = Integer.parseInt(ageField.getText().trim());
                if (age <= 0 || age > 100) {
                    throw new NumberFormatException();
                }
            } catch (NumberFormatException ex) {
                JOptionPane.showMessageDialog(studentFrame,
                        "Please enter a valid age (1-100)!", "Input Error", JOptionPane.ERROR_MESSAGE);
                return;
            }

            String dayStr = dayField.getText().trim();
            String monthStr = monthField.getText().trim();
            String yearStr = yearField.getText().trim();
            if (!validateDate(dayStr, monthStr, yearStr)) {
                JOptionPane.showMessageDialog(studentFrame,
                        "Invalid date!\n" +
                        "  Day   : 1-31\n" +
                        "  Month : full name (e.g. January)\n" +
                        "  Year  : 4-digit number",
                        "Input Error", JOptionPane.ERROR_MESSAGE);
                return;
            }

            String dateSubmitted = dayStr + " " + monthStr + " " + yearStr;

            SimpleDateFormat dateTimeFormat = new SimpleDateFormat("yyyy-MM-dd HH:mm:ss");
            SimpleDateFormat timeFormat = new SimpleDateFormat("hh:mm a");
            String currentDateTime = dateTimeFormat.format(new Date());
            String currentTime = timeFormat.format(new Date());
            String compId = computerName + " (" + computerIP + ")";

            String assignedId;
            synchronized (idLock) {
                assignedId = String.valueOf(studentIdCounter);
                studentIdCounter++;
            }

            Student student = new Student(
                    assignedId, nameField.getText().trim(), age,
                    sectionField.getText().trim(), currentTime, currentDateTime,
                    "Present", "Student", dateSubmitted, compId
            );

            synchronized (students) {
                students.add(student);
            }
            saveStudentToDatabase(student);

            // Show confirmation and close app (NOT Windows)
            JOptionPane.showMessageDialog(studentFrame,
                    "✅ Attendance Recorded Successfully!\n\n" +
                    "ID Number : " + student.getId() + "\n" +
                    "Name      : " + student.getName() + "\n" +
                    "Age       : " + student.getAge() + "\n" +
                    "Section   : " + student.getSection() + "\n" +
                    "Date      : " + dateSubmitted + "\n" +
                    "Time      : " + student.getTimeOfDay() + "\n" +
                    "Status    : " + student.getStatus() + "\n" +
                    "Computer  : " + computerName + "\n\n" +
                    "Application will close in 3 seconds...\n" +
                    "You can now use your PC normally.",
                    "Attendance Confirmation", JOptionPane.INFORMATION_MESSAGE);

            javax.swing.Timer exitTimer = new javax.swing.Timer(3000, evt -> {
                studentFrame.dispose();
                System.exit(0); // Close the entire program
            });
            exitTimer.setRepeats(false);
            exitTimer.start();
        });

        backButton.addActionListener(e -> {
            resetInactivityTimer();
            studentFrame.dispose();
            mainFrameRef.setVisible(true);
        });

        studentFrame.add(panel);
        studentFrame.setVisible(true);
    }

    private static JTextField newWhiteTextField(int cols) {
        JTextField tf = new JTextField(cols);
        tf.setBackground(new Color(245, 245, 245));
        tf.setForeground(TEXT_COLOR);
        tf.setFont(new Font("Arial", Font.PLAIN, 14));
        tf.setBorder(BorderFactory.createLineBorder(TEXT_COLOR, 1));
        return tf;
    }

    private static void addLabel(JPanel p, String text) {
        JLabel l = new JLabel(text);
        l.setForeground(TEXT_COLOR);
        l.setFont(new Font("Arial", Font.BOLD, 12));
        p.add(l);
    }

    private static boolean validateDate(String dayStr, String monthStr, String yearStr) {
        try {
            int day = Integer.parseInt(dayStr);
            int year = Integer.parseInt(yearStr);
            if (day < 1 || day > 31 || year < 1900 || year > 2100) {
                return false;
            }
            if (!VALID_MONTHS.contains(monthStr.toLowerCase())) {
                return false;
            }
            return true;
        } catch (NumberFormatException e) {
            return false;
        }
    }

    // ═══════════════════════════════════════════════════════════════════════════
    //  TEACHER PANEL WITH EXPORT FILES FEATURE
    // ═══════════════════════════════════════════════════════════════════════════
    private static void showTeacherPanel(JFrame mainFrame) {
        if (autoRefreshTimer != null) {
            autoRefreshTimer.stop();
        }
        loadStudentsFromDatabase();

        JFrame teacherFrame = new JFrame("Teacher Panel - " + currentUser + " [" + computerName + "]");
        
        // Make full screen
        Dimension screenSize = Toolkit.getDefaultToolkit().getScreenSize();
        teacherFrame.setSize(screenSize);
        teacherFrame.setLocationRelativeTo(null);
        teacherFrame.setDefaultCloseOperation(JFrame.DO_NOTHING_ON_CLOSE);
        teacherFrame.setResizable(false);
        teacherFrame.setUndecorated(true);
        teacherFrame.setAlwaysOnTop(true);

        teacherFrame.addWindowListener(new WindowAdapter() {
            @Override
            public void windowClosing(WindowEvent e) {
                // Do nothing - prevents closing
            }
        });

        teacherFrame.addMouseListener(new MouseAdapter() {
            @Override
            public void mouseClicked(MouseEvent e) {
                resetInactivityTimer();
            }
        });

        BackgroundPanel panel = new BackgroundPanel(BACKGROUND_IMAGE) {
            @Override
            protected void paintComponent(Graphics g) {
                super.paintComponent(g);
                if (backgroundImage == null) {
                    Graphics2D g2d = (Graphics2D) g;
                    g2d.setPaint(new GradientPaint(
                            0, 0, new Color(230, 230, 230),
                            0, getHeight(), new Color(190, 190, 190)));
                    g2d.fillRect(0, 0, getWidth(), getHeight());
                }
            }
        };
        panel.setLayout(new BorderLayout());
        panel.setOpaque(false);
        // Removed blue border as requested
        
        // Header
        JPanel headerPanel = new JPanel(new BorderLayout());
        headerPanel.setOpaque(false);
        headerPanel.setBorder(BorderFactory.createEmptyBorder(10, 10, 10, 10));

        JLabel titleLabel = new JLabel("Teacher Panel", JLabel.CENTER);
        titleLabel.setFont(new Font("Arial", Font.BOLD, 36)); // Increased
        titleLabel.setForeground(Color.WHITE); // Changed to white for better visibility

        JPanel rightPanel = new JPanel();
        rightPanel.setLayout(new BoxLayout(rightPanel, BoxLayout.Y_AXIS));
        rightPanel.setOpaque(false);

        JLabel teacherLabel = new JLabel("Teacher: " + currentUser + " | Total: " + students.size(), JLabel.RIGHT);
        teacherLabel.setFont(new Font("Arial", Font.PLAIN, 18)); // Increased
        teacherLabel.setForeground(Color.WHITE); // White for better visibility
        teacherLabel.setAlignmentX(Component.RIGHT_ALIGNMENT);

        JLabel statusLabel = new JLabel("Mode: " + (isOfflineMode ? "OFFLINE" : "ONLINE"), JLabel.RIGHT);
        statusLabel.setFont(new Font("Arial", Font.BOLD, 14)); // Increased
        statusLabel.setForeground(isOfflineMode ? Color.ORANGE : Color.GREEN);
        statusLabel.setAlignmentX(Component.RIGHT_ALIGNMENT);

        rightPanel.add(teacherLabel);
        rightPanel.add(statusLabel);
        headerPanel.add(titleLabel, BorderLayout.CENTER);
        headerPanel.add(rightPanel, BorderLayout.EAST);
        panel.add(headerPanel, BorderLayout.NORTH);

        // Table
        String[] columnNames = {"ID", "Name", "Age", "Section", "Date Submitted", "Time", "Status", "Submitted By", "Computer"};
        DefaultTableModel tableModel = readOnlyModel(columnNames);

        populateModel(tableModel);

        JTable studentTable = new JTable(tableModel);
        studentTable.setEnabled(false);
        studentTable.setBackground(new Color(245, 245, 245));
        studentTable.setGridColor(Color.LIGHT_GRAY);
        studentTable.setAutoResizeMode(JTable.AUTO_RESIZE_ALL_COLUMNS);

        JScrollPane scrollPane = new JScrollPane(studentTable);
        scrollPane.setBorder(BorderFactory.createEmptyBorder(10, 10, 10, 10));
        panel.add(scrollPane, BorderLayout.CENTER);

        // Buttons
        JPanel buttonPanel = new JPanel();
        buttonPanel.setOpaque(false);
        buttonPanel.setBorder(BorderFactory.createEmptyBorder(10, 0, 10, 0));

        JButton addButton = new JButton("Add Student");
        JButton exportButton = new JButton("Export Files");  // Exports both TXT and CSV
        JButton refreshButton = new JButton("Refresh Now");
        JButton logoutButton = new JButton("Logout");
        JButton exitButton = new JButton("EXIT APP");

        styleButton(addButton);
        styleButton(exportButton);
        styleButton(refreshButton);
        styleButton(logoutButton);
        
        // Style exit button similarly but red
        exitButton.setBackground(new Color(211, 47, 47));
        exitButton.setForeground(Color.WHITE);
        exitButton.setFocusPainted(false);
        exitButton.setFont(new Font("Arial", Font.BOLD, 16));
        exitButton.setBorder(BorderFactory.createLineBorder(new Color(180, 0, 0), 2));
        exitButton.setPreferredSize(new Dimension(180, 45));

        buttonPanel.add(addButton);
        buttonPanel.add(exportButton);
        buttonPanel.add(refreshButton);
        buttonPanel.add(logoutButton);
        buttonPanel.add(exitButton);
        panel.add(buttonPanel, BorderLayout.SOUTH);

        // Auto-refresh
        autoRefreshTimer = new javax.swing.Timer(5000, evt -> {
            loadStudentsFromDatabase();
            populateModel(tableModel);
            teacherLabel.setText("Teacher: " + currentUser + " | Total: " + students.size() +
                    " | Last update: " + new SimpleDateFormat("hh:mm:ss a").format(new Date()));
            checkDatabaseConnection();
            statusLabel.setText("Mode: " + (isOfflineMode ? "OFFLINE" : "ONLINE"));
            statusLabel.setForeground(isOfflineMode ? Color.ORANGE : Color.GREEN);
        });
        autoRefreshTimer.start();

        // Actions
        addButton.addActionListener(e -> {
            resetInactivityTimer();
            showAddDialog(teacherFrame, tableModel, teacherLabel, false);
        });
        
        exportButton.addActionListener(e -> {
            resetInactivityTimer();
            exportFiles(teacherFrame);  // Export both TXT and CSV
        });
        
        refreshButton.addActionListener(e -> {
            resetInactivityTimer();
            loadStudentsFromDatabase();
            populateModel(tableModel);
            teacherLabel.setText("Teacher: " + currentUser + " | Total: " + students.size());
        });
        
        logoutButton.addActionListener(e -> {
            resetInactivityTimer();
            if (autoRefreshTimer != null) {
                autoRefreshTimer.stop();
            }
            logActivity("LOGOUT", "Teacher logged out", currentUser);
            currentUser = "";
            userRole = "";
            teacherFrame.dispose();
            mainFrameRef.setVisible(true);
        });
        
        exitButton.addActionListener(e -> {
            resetInactivityTimer();
            int confirm = JOptionPane.showConfirmDialog(teacherFrame,
                    "Are you sure you want to exit the application?",
                    "Exit Confirmation", JOptionPane.YES_NO_OPTION);
            if (confirm == JOptionPane.YES_OPTION) {
                teacherFrame.dispose();
                shutdownApplication();
            }
        });

        teacherFrame.add(panel);
        teacherFrame.setVisible(true);
    }

    // ═══════════════════════════════════════════════════════════════════════════
    //  ADMIN PANEL
    // ═══════════════════════════════════════════════════════════════════════════
    private static void showAdminPanel(JFrame mainFrame) {
        if (autoRefreshTimer != null) {
            autoRefreshTimer.stop();
        }
        loadStudentsFromDatabase();

        JFrame adminFrame = new JFrame("Admin Panel - " + currentUser + " [" + computerName + "]");
        
        // Make full screen
        Dimension screenSize = Toolkit.getDefaultToolkit().getScreenSize();
        adminFrame.setSize(screenSize);
        adminFrame.setLocationRelativeTo(null);
        adminFrame.setDefaultCloseOperation(JFrame.DO_NOTHING_ON_CLOSE);
        adminFrame.setResizable(false);
        adminFrame.setUndecorated(true);
        adminFrame.setAlwaysOnTop(true);

        adminFrame.addWindowListener(new WindowAdapter() {
            @Override
            public void windowClosing(WindowEvent e) {
                // Do nothing - prevents closing
            }
        });

        adminFrame.addMouseListener(new MouseAdapter() {
            @Override
            public void mouseClicked(MouseEvent e) {
                resetInactivityTimer();
            }
        });

        BackgroundPanel panel = new BackgroundPanel(BACKGROUND_IMAGE) {
            @Override
            protected void paintComponent(Graphics g) {
                super.paintComponent(g);
                if (backgroundImage == null) {
                    Graphics2D g2d = (Graphics2D) g;
                    g2d.setPaint(new GradientPaint(
                            0, 0, new Color(230, 230, 230),
                            0, getHeight(), new Color(190, 190, 190)));
                    g2d.fillRect(0, 0, getWidth(), getHeight());
                }
            }
        };
        panel.setLayout(new BorderLayout());
        panel.setOpaque(false);
        // Removed blue border as requested

        // Header
        JPanel headerPanel = new JPanel(new BorderLayout());
        headerPanel.setOpaque(false);
        headerPanel.setBorder(BorderFactory.createEmptyBorder(10, 10, 10, 10));

        JLabel titleLabel = new JLabel("Admin Panel - Full Control & Monitoring", JLabel.CENTER);
        titleLabel.setFont(new Font("Arial", Font.BOLD, 36)); // Increased
        titleLabel.setForeground(Color.WHITE); // Changed to white for better visibility

        JPanel rightPanel = new JPanel();
        rightPanel.setLayout(new BoxLayout(rightPanel, BoxLayout.Y_AXIS));
        rightPanel.setOpaque(false);

        JLabel adminLabel = new JLabel("Admin: " + currentUser + " | Total: " + students.size(), JLabel.RIGHT);
        adminLabel.setFont(new Font("Arial", Font.PLAIN, 18)); // Increased
        adminLabel.setForeground(Color.WHITE); // White for better visibility
        adminLabel.setAlignmentX(Component.RIGHT_ALIGNMENT);

        JLabel statusLabel = new JLabel("Mode: " + (isOfflineMode ? "OFFLINE" : "ONLINE"), JLabel.RIGHT);
        statusLabel.setFont(new Font("Arial", Font.BOLD, 14)); // Increased
        statusLabel.setForeground(isOfflineMode ? Color.ORANGE : Color.GREEN);
        statusLabel.setAlignmentX(Component.RIGHT_ALIGNMENT);

        rightPanel.add(adminLabel);
        rightPanel.add(statusLabel);
        headerPanel.add(titleLabel, BorderLayout.CENTER);
        headerPanel.add(rightPanel, BorderLayout.EAST);
        panel.add(headerPanel, BorderLayout.NORTH);

        // Table
        String[] columnNames = {"ID", "Name", "Age", "Section", "Date Submitted", "Time", "Status", "Submitted By", "Computer"};
        DefaultTableModel tableModel = readOnlyModel(columnNames);
        populateModel(tableModel);

        JTable studentTable = new JTable(tableModel);
        studentTable.setBackground(new Color(245, 245, 245));
        studentTable.setGridColor(Color.LIGHT_GRAY);
        studentTable.setSelectionMode(ListSelectionModel.SINGLE_SELECTION);
        studentTable.setAutoResizeMode(JTable.AUTO_RESIZE_ALL_COLUMNS);

        JScrollPane scrollPane = new JScrollPane(studentTable);
        scrollPane.setBorder(BorderFactory.createEmptyBorder(10, 10, 10, 10));
        panel.add(scrollPane, BorderLayout.CENTER);

        // Buttons
        JPanel buttonPanel = new JPanel();
        buttonPanel.setOpaque(false);
        buttonPanel.setBorder(BorderFactory.createEmptyBorder(10, 0, 10, 0));

        JButton addButton = new JButton("Add");
        JButton editButton = new JButton("Edit");
        JButton deleteButton = new JButton("Delete");
        JButton exportButton = new JButton("Export Files");
        JButton logsButton = new JButton("View Logs");
        JButton refreshButton = new JButton("Refresh");
        JButton logoutButton = new JButton("Logout");
        JButton exitButton = new JButton("EXIT APP");

        styleButton(addButton);
        styleButton(editButton);
        styleButton(deleteButton);
        styleButton(exportButton);
        styleButton(logsButton);
        styleButton(refreshButton);
        styleButton(logoutButton);
        
        // Style exit button similarly but red
        exitButton.setBackground(new Color(211, 47, 47));
        exitButton.setForeground(Color.WHITE);
        exitButton.setFocusPainted(false);
        exitButton.setFont(new Font("Arial", Font.BOLD, 16));
        exitButton.setBorder(BorderFactory.createLineBorder(new Color(180, 0, 0), 2));
        exitButton.setPreferredSize(new Dimension(180, 45));

        buttonPanel.add(addButton);
        buttonPanel.add(editButton);
        buttonPanel.add(deleteButton);
        buttonPanel.add(exportButton);
        buttonPanel.add(logsButton);
        buttonPanel.add(refreshButton);
        buttonPanel.add(logoutButton);
        buttonPanel.add(exitButton);
        panel.add(buttonPanel, BorderLayout.SOUTH);

        // Auto-refresh
        autoRefreshTimer = new javax.swing.Timer(5000, evt -> {
            loadStudentsFromDatabase();
            populateModel(tableModel);
            adminLabel.setText("Admin: " + currentUser + " | Total: " + students.size() +
                    " | Last update: " + new SimpleDateFormat("hh:mm:ss a").format(new Date()));
            checkDatabaseConnection();
            statusLabel.setText("Mode: " + (isOfflineMode ? "OFFLINE" : "ONLINE"));
            statusLabel.setForeground(isOfflineMode ? Color.ORANGE : Color.GREEN);
        });
        autoRefreshTimer.start();

        // Actions
        addButton.addActionListener(e -> {
            resetInactivityTimer();
            showAddDialog(adminFrame, tableModel, adminLabel, true);
        });

        editButton.addActionListener(e -> {
            resetInactivityTimer();
            int row = studentTable.getSelectedRow();
            if (row >= 0 && row < students.size()) {
                Student s;
                synchronized (students) {
                    s = students.get(row);
                }
                showEditDialog(adminFrame, s, tableModel, adminLabel);
            } else {
                JOptionPane.showMessageDialog(adminFrame,
                        "Please select a student!", "Selection Required", JOptionPane.WARNING_MESSAGE);
            }
        });

        deleteButton.addActionListener(e -> {
            resetInactivityTimer();
            int row = studentTable.getSelectedRow();
            if (row >= 0 && row < students.size()) {
                int confirm = JOptionPane.showConfirmDialog(adminFrame,
                        "Delete this student record?", "Confirm", JOptionPane.YES_NO_OPTION);
                if (confirm == JOptionPane.YES_OPTION) {
                    Student s;
                    synchronized (students) {
                        s = students.remove(row);
                    }
                    deleteStudentFromDatabase(s.getId());
                    tableModel.removeRow(row);
                    adminLabel.setText("Admin: " + currentUser + " | Total: " + students.size());
                }
            } else {
                JOptionPane.showMessageDialog(adminFrame,
                        "Please select a student!", "Selection Required", JOptionPane.WARNING_MESSAGE);
            }
        });

        exportButton.addActionListener(e -> {
            resetInactivityTimer();
            exportFiles(adminFrame);
        });
        
        logsButton.addActionListener(e -> {
            resetInactivityTimer();
            showActivityLogs(adminFrame);
        });

        refreshButton.addActionListener(e -> {
            resetInactivityTimer();
            loadStudentsFromDatabase();
            populateModel(tableModel);
            adminLabel.setText("Admin: " + currentUser + " | Total: " + students.size());
        });

        logoutButton.addActionListener(e -> {
            resetInactivityTimer();
            if (autoRefreshTimer != null) {
                autoRefreshTimer.stop();
            }
            logActivity("LOGOUT", "Admin logged out", currentUser);
            currentUser = "";
            userRole = "";
            adminFrame.dispose();
            mainFrameRef.setVisible(true);
        });

        exitButton.addActionListener(e -> {
            resetInactivityTimer();
            int confirm = JOptionPane.showConfirmDialog(adminFrame,
                    "Are you sure you want to exit the application?",
                    "Exit Confirmation", JOptionPane.YES_NO_OPTION);
            if (confirm == JOptionPane.YES_OPTION) {
                adminFrame.dispose();
                shutdownApplication();
            }
        });

        adminFrame.add(panel);
        adminFrame.setVisible(true);
    }

    // ═══════════════════════════════════════════════════════════════════════════
    //  HELPER FUNCTIONS
    // ═══════════════════════════════════════════════════════════════════════════
    private static void styleButton(JButton b) {
        b.setBackground(new Color(240, 240, 240));
        b.setForeground(TEXT_COLOR);
        b.setFocusPainted(false);
        b.setFont(new Font("Arial", Font.BOLD, 16)); // Medium font
        b.setBorder(BorderFactory.createLineBorder(TEXT_COLOR, 2));
        b.setPreferredSize(new Dimension(180, 45)); // Medium size
    }

    private static DefaultTableModel readOnlyModel(String[] cols) {
        return new DefaultTableModel(cols, 0) {
            @Override
            public boolean isCellEditable(int row, int col) {
                return false;
            }
        };
    }

    private static void populateModel(DefaultTableModel model) {
        model.setRowCount(0);
        java.util.List<Student> snapshot;
        synchronized (students) {
            snapshot = new ArrayList<>(students);
        }
        for (Student s : snapshot) {
            model.addRow(new Object[]{
                s.getId(), s.getName(), s.getAge(), s.getSection(),
                s.getDateSubmitted(), s.getTimeOfDay(), s.getStatus(),
                s.getSubmittedBy(), s.getComputerId()
            });
        }
    }

    // ═══════════════════════════════════════════════════════════════════════════
    //  EXPORT FILES (BOTH TXT AND CSV)
    //  Format: User_Tracker_DD_Month_YYYY_HHMMSS.txt and .csv
    // ═══════════════════════════════════════════════════════════════════════════
    private static void exportFiles(JFrame parent) {
        if (students.isEmpty()) {
            JOptionPane.showMessageDialog(parent, "No data to export!", 
                "Error", JOptionPane.WARNING_MESSAGE);
            return;
        }

        JFileChooser fileChooser = new JFileChooser();
        fileChooser.setDialogTitle("Select Export Directory");
        fileChooser.setFileSelectionMode(JFileChooser.DIRECTORIES_ONLY);
        
        // Default to user documents
        String userHome = System.getProperty("user.home");
        File defaultDir = new File(userHome, "Documents");
        if (defaultDir.exists()) {
            fileChooser.setCurrentDirectory(defaultDir);
        }

        int userSelection = fileChooser.showSaveDialog(parent);
        if (userSelection != JFileChooser.APPROVE_OPTION) {
            return;
        }

        File exportDir = fileChooser.getSelectedFile();
        SimpleDateFormat sdf = new SimpleDateFormat("dd_MMMM_yyyy_HHmmss");
        String timestamp = sdf.format(new Date());
        
        File fileTxt = new File(exportDir, "User_Tracker_" + timestamp + ".txt");
        File fileCsv = new File(exportDir, "User_Tracker_" + timestamp + ".csv");

        // Export TXT
        try (FileWriter writer = new FileWriter(fileTxt)) {
            writer.write("==============================================\n");
            writer.write("   ATTENDANCE SYSTEM - DATA EXPORT\n");
            writer.write("==============================================\n");
            writer.write("Export Time: " + new SimpleDateFormat("dd MMMM yyyy HH:mm:ss").format(new Date()) + "\n");
            writer.write("Computer: " + computerName + " (" + computerIP + ")\n");
            writer.write("Exported By: " + currentUser + "\n");
            writer.write("Total Students: " + students.size() + "\n");
            writer.write("Mode: " + (isOfflineMode ? "OFFLINE" : "ONLINE") + "\n");
            writer.write("==============================================\n\n");

            java.util.List<Student> snapshot;
            synchronized (students) {
                snapshot = new ArrayList<>(students);
            }

            for (Student s : snapshot) {
                writer.write("ID: " + s.getId() + "\n");
                writer.write("Name: " + s.getName() + "\n");
                writer.write("Age: " + s.getAge() + "\n");
                writer.write("Section: " + s.getSection() + "\n");
                writer.write("Status: " + s.getStatus() + "\n");
                writer.write("Date Submitted: " + s.getDateSubmitted() + "\n");
                writer.write("Time: " + s.getTimeOfDay() + "\n");
                writer.write("Submitted By: " + s.getSubmittedBy() + "\n");
                writer.write("Computer: " + s.getComputerId() + "\n");
                writer.write("----------------------------------------------\n");
            }
        } catch (IOException e) {
            JOptionPane.showMessageDialog(parent, "TXT export failed: " + e.getMessage(), 
                "Error", JOptionPane.ERROR_MESSAGE);
            return;
        }

        // Export CSV
        try (FileWriter writer = new FileWriter(fileCsv)) {
            writer.write("ID,Name,Age,Section,Date Submitted,Time,Status,Submitted By,Computer\n");

            java.util.List<Student> snapshot;
            synchronized (students) {
                snapshot = new ArrayList<>(students);
            }

            for (Student s : snapshot) {
                writer.write(
                        csvQuote(s.getId()) + "," +
                        csvQuote(s.getName()) + "," +
                        csvQuote(String.valueOf(s.getAge())) + "," +
                        csvQuote(s.getSection()) + "," +
                        csvQuote(s.getDateSubmitted()) + "," +
                        csvQuote(s.getTimeOfDay()) + "," +
                        csvQuote(s.getStatus()) + "," +
                        csvQuote(s.getSubmittedBy()) + "," +
                        csvQuote(s.getComputerId()) + "\n");
            }
            
            JOptionPane.showMessageDialog(parent, "Files exported successfully to:\n" + exportDir.getAbsolutePath(), 
                "Success", JOptionPane.INFORMATION_MESSAGE);

        } catch (IOException e) {
            JOptionPane.showMessageDialog(parent, "CSV export failed: " + e.getMessage(), 
                "Error", JOptionPane.ERROR_MESSAGE);
        }
        
        logActivity("EXPORT", "Data exported to TXT and CSV", currentUser);
    }

    private static String csvQuote(String value) {
        if (value == null) {
            return "\"\"";
        }
        return "\"" + value.replace("\"", "\"\"") + "\"";
    }

    // ═══════════════════════════════════════════════════════════════════════════
    //  ADD STUDENT DIALOG
    // ═══════════════════════════════════════════════════════════════════════════
    private static void showAddDialog(JFrame parent, DefaultTableModel model,
            JLabel label, boolean isAdmin) {
        JDialog dialog = new JDialog(parent, "Add New Student", true);
        dialog.setSize(450, 500);
        dialog.setLocationRelativeTo(parent);

        JPanel panel = new JPanel(new GridLayout(9, 2, 10, 10));
        panel.setBorder(BorderFactory.createEmptyBorder(20, 20, 20, 20));
        panel.setBackground(new Color(240, 240, 240));

        addLabel(panel, "ID:");
        JLabel idLabel = new JLabel(String.valueOf(studentIdCounter));
        idLabel.setForeground(TEXT_COLOR);
        idLabel.setFont(new Font("Arial", Font.BOLD, 14));
        panel.add(idLabel);

        addLabel(panel, "Name:");
        JTextField nameField = newWhiteTextField(15);
        ((AbstractDocument) nameField.getDocument()).setDocumentFilter(new LettersOnlyFilter());
        panel.add(nameField);

        addLabel(panel, "Age:");
        JTextField ageField = newWhiteTextField(5);
        ((AbstractDocument) ageField.getDocument()).setDocumentFilter(new DigitsOnlyFilter());
        panel.add(ageField);

        addLabel(panel, "Section:");
        JTextField sectionField = newWhiteTextField(10);
        panel.add(sectionField);

        Calendar cal = Calendar.getInstance();
        addLabel(panel, "Day:");
        JTextField dayField = newWhiteTextField(5);
        dayField.setText(String.valueOf(cal.get(Calendar.DAY_OF_MONTH)));
        panel.add(dayField);

        addLabel(panel, "Month:");
        JTextField monthField = newWhiteTextField(10);
        monthField.setText(new SimpleDateFormat("MMMM").format(cal.getTime()));
        panel.add(monthField);

        addLabel(panel, "Year:");
        JTextField yearField = newWhiteTextField(10);
        yearField.setText(String.valueOf(cal.get(Calendar.YEAR)));
        panel.add(yearField);

        addLabel(panel, "Status:");
        JComboBox<String> statusBox = new JComboBox<>(new String[]{"Present", "Absent", "Late"});
        statusBox.setBackground(new Color(245, 245, 245));
        statusBox.setForeground(TEXT_COLOR);
        panel.add(statusBox);

        // Display current date
        addLabel(panel, "Current Date:");
        JLabel currentDateLabel = new JLabel(new SimpleDateFormat("dd MMMM yyyy").format(new Date()));
        currentDateLabel.setFont(new Font("Arial", Font.BOLD, 12));
        currentDateLabel.setForeground(TEXT_COLOR);
        panel.add(currentDateLabel);

        JButton saveBtn = new JButton("Save");
        JButton cancelBtn = new JButton("Cancel");
        styleButton(saveBtn);
        styleButton(cancelBtn);
        
        JPanel btnPanel = new JPanel();
        btnPanel.setBackground(new Color(240, 240, 240));
        btnPanel.add(saveBtn);
        btnPanel.add(cancelBtn);

        dialog.add(panel, BorderLayout.CENTER);
        dialog.add(btnPanel, BorderLayout.SOUTH);

        saveBtn.addActionListener(e -> {
            if (nameField.getText().trim().isEmpty() ||
                    ageField.getText().trim().isEmpty() ||
                    sectionField.getText().trim().isEmpty()) {
                JOptionPane.showMessageDialog(dialog,
                        "Please fill all fields!", "Error", JOptionPane.ERROR_MESSAGE);
                return;
            }
            if (!validateDate(dayField.getText().trim(), monthField.getText().trim(), yearField.getText().trim())) {
                JOptionPane.showMessageDialog(dialog,
                        "Invalid date!", "Error", JOptionPane.ERROR_MESSAGE);
                return;
            }
            try {
                int age = Integer.parseInt(ageField.getText().trim());
                if (age <= 0 || age > 100) {
                    throw new NumberFormatException();
                }

                String assignedId;
                synchronized (idLock) {
                    assignedId = String.valueOf(studentIdCounter);
                    studentIdCounter++;
                }

                Student student = new Student(
                        assignedId, nameField.getText().trim(), age,
                        sectionField.getText().trim(),
                        new SimpleDateFormat("hh:mm a").format(new Date()),
                        new SimpleDateFormat("yyyy-MM-dd HH:mm:ss").format(new Date()),
                        (String) statusBox.getSelectedItem(),
                        currentUser,
                        dayField.getText().trim() + " " + monthField.getText().trim() + " " + yearField.getText().trim(),
                        computerName + " (" + computerIP + ")"
                );

                synchronized (students) {
                    students.add(student);
                }
                saveStudentToDatabase(student);

                model.addRow(new Object[]{
                    student.getId(), student.getName(), student.getAge(), student.getSection(),
                    student.getDateSubmitted(), student.getTimeOfDay(), student.getStatus(),
                    student.getSubmittedBy(), student.getComputerId()
                });
                label.setText((isAdmin ? "Admin: " : "Teacher: ") + currentUser + " | Total: " + students.size());

                dialog.dispose();
                JOptionPane.showMessageDialog(parent, "Student added successfully!", "Success", JOptionPane.INFORMATION_MESSAGE);
            } catch (NumberFormatException ex) {
                JOptionPane.showMessageDialog(dialog, "Invalid age!", "Error", JOptionPane.ERROR_MESSAGE);
            }
        });

        cancelBtn.addActionListener(e -> dialog.dispose());
        dialog.setVisible(true);
    }

    // ═══════════════════════════════════════════════════════════════════════════
    //  EDIT STUDENT DIALOG
    // ═══════════════════════════════════════════════════════════════════════════
    private static void showEditDialog(JFrame parent, Student student,
            DefaultTableModel model, JLabel label) {
        JDialog dialog = new JDialog(parent, "Edit Student", true);
        dialog.setSize(450, 500);
        dialog.setLocationRelativeTo(parent);

        JPanel panel = new JPanel(new GridLayout(8, 2, 10, 10));
        panel.setBorder(BorderFactory.createEmptyBorder(20, 20, 20, 20));
        panel.setBackground(new Color(240, 240, 240));

        addLabel(panel, "ID:");
        JLabel idLabel = new JLabel(student.getId());
        idLabel.setForeground(TEXT_COLOR);
        idLabel.setFont(new Font("Arial", Font.BOLD, 14));
        panel.add(idLabel);

        addLabel(panel, "Name:");
        JTextField nameField = newWhiteTextField(20);
        ((AbstractDocument) nameField.getDocument()).setDocumentFilter(new LettersOnlyFilter());
        nameField.setText(student.getName());
        panel.add(nameField);

        addLabel(panel, "Age:");
        JTextField ageField = newWhiteTextField(5);
        ((AbstractDocument) ageField.getDocument()).setDocumentFilter(new DigitsOnlyFilter());
        ageField.setText(String.valueOf(student.getAge()));
        panel.add(ageField);

        addLabel(panel, "Section:");
        JTextField sectionField = newWhiteTextField(10);
        sectionField.setText(student.getSection());
        panel.add(sectionField);

        String[] dateParts = student.getDateSubmitted().split(" ");
        addLabel(panel, "Day:");
        JTextField dayField = newWhiteTextField(5);
        dayField.setText(dateParts.length > 0 ? dateParts[0] : "");
        panel.add(dayField);

        addLabel(panel, "Month:");
        JTextField monthField = newWhiteTextField(10);
        monthField.setText(dateParts.length > 1 ? dateParts[1] : "");
        panel.add(monthField);

        addLabel(panel, "Year:");
        JTextField yearField = newWhiteTextField(10);
        yearField.setText(dateParts.length > 2 ? dateParts[2] : "");
        panel.add(yearField);

        addLabel(panel, "Status:");
        JComboBox<String> statusBox = new JComboBox<>(new String[]{"Present", "Absent", "Late"});
        statusBox.setSelectedItem(student.getStatus());
        statusBox.setBackground(new Color(245, 245, 245));
        statusBox.setForeground(TEXT_COLOR);
        panel.add(statusBox);

        JButton saveBtn = new JButton("Save");
        JButton cancelBtn = new JButton("Cancel");
        styleButton(saveBtn);
        styleButton(cancelBtn);
        
        JPanel btnPanel = new JPanel();
        btnPanel.setBackground(new Color(240, 240, 240));
        btnPanel.add(saveBtn);
        btnPanel.add(cancelBtn);

        dialog.add(panel, BorderLayout.CENTER);
        dialog.add(btnPanel, BorderLayout.SOUTH);

        saveBtn.addActionListener(e -> {
            if (!validateDate(dayField.getText().trim(), monthField.getText().trim(), yearField.getText().trim())) {
                JOptionPane.showMessageDialog(dialog, "Invalid date!", "Error", JOptionPane.ERROR_MESSAGE);
                return;
            }
            try {
                int age = Integer.parseInt(ageField.getText().trim());
                if (age <= 0 || age > 100) {
                    throw new NumberFormatException();
                }

                student.setName(nameField.getText().trim());
                student.setAge(age);
                student.setSection(sectionField.getText().trim());
                student.setStatus((String) statusBox.getSelectedItem());
                student.setDateSubmitted(dayField.getText().trim() + " " +
                        monthField.getText().trim() + " " +
                        yearField.getText().trim());

                updateStudentInDatabase(student);

                loadStudentsFromDatabase();
                populateModel(model);
                label.setText("Admin: " + currentUser + " | Total: " + students.size());

                dialog.dispose();
                JOptionPane.showMessageDialog(parent, "Student updated successfully!", "Success", JOptionPane.INFORMATION_MESSAGE);
            } catch (NumberFormatException ex) {
                JOptionPane.showMessageDialog(dialog, "Invalid age!", "Error", JOptionPane.ERROR_MESSAGE);
            }
        });

        cancelBtn.addActionListener(e -> dialog.dispose());
        dialog.setVisible(true);
    }

    // ═══════════════════════════════════════════════════════════════════════════
    //  ACTIVITY LOGS VIEWER
    // ═══════════════════════════════════════════════════════════════════════════
    private static void showActivityLogs(JFrame parent) {
        if (isOfflineMode) {
            JOptionPane.showMessageDialog(parent, 
                "Activity logs require database connection!\nCurrently in OFFLINE mode.", 
                "Offline Mode", JOptionPane.WARNING_MESSAGE);
            return;
        }
        
        synchronized (connLock) {
            if (connection == null) {
                JOptionPane.showMessageDialog(parent, "Database not connected!", "Error", JOptionPane.ERROR_MESSAGE);
                return;
            }
            try (Statement stmt = connection.createStatement();
                 ResultSet rs = stmt.executeQuery(
                    "SELECT * FROM activity_log ORDER BY timestamp DESC LIMIT 100")) {

                String[] cols = {"Computer", "Activity", "Details", "User", "Time"};
                DefaultTableModel model = new DefaultTableModel(cols, 0) {
                    @Override
                    public boolean isCellEditable(int r, int c) {
                        return false;
                    }
                };

                while (rs.next()) {
                    model.addRow(new Object[]{
                        rs.getString("computer_id"),
                        rs.getString("activity_type"),
                        rs.getString("activity_details"),
                        rs.getString("user_name"),
                        rs.getString("timestamp")
                    });
                }

                JTable table = new JTable(model);
                table.setEnabled(false);

                JDialog dialog = new JDialog(parent, "Activity Logs (Last 100)", true);
                dialog.setSize(900, 500);
                dialog.setLocationRelativeTo(parent);
                dialog.add(new JScrollPane(table));
                dialog.setVisible(true);

            } catch (SQLException e) {
                JOptionPane.showMessageDialog(parent,
                        "Error loading logs: " + e.getMessage(), "Error", JOptionPane.ERROR_MESSAGE);
            }
        }
    }
}



// ═══════════════════════════════════════════════════════════════════════════
//  STUDENT MODEL CLASS
// ═══════════════════════════════════════════════════════════════════════════
class Student {
    private String id, name, section, timeOfDay, dateTime, status, submittedBy, dateSubmitted, computerId;
    private int age;

    public Student(String id, String name, int age, String section,
            String timeOfDay, String dateTime, String status,
            String submittedBy, String dateSubmitted, String computerId) {
        this.id = id;
        this.name = name;
        this.age = age;
        this.section = section;
        this.timeOfDay = timeOfDay;
        this.dateTime = dateTime;
        this.status = status;
        this.submittedBy = submittedBy;
        this.dateSubmitted = dateSubmitted;
        this.computerId = computerId;
    }

    // Getters
    public String getId() { return id; }
    public String getName() { return name; }
    public int getAge() { return age; }
    public String getSection() { return section; }
    public String getTimeOfDay() { return timeOfDay; }
    public String getDateTime() { return dateTime; }
    public String getStatus() { return status; }
    public String getSubmittedBy() { return submittedBy; }
    public String getDateSubmitted() { return dateSubmitted; }
    public String getComputerId() { return computerId; }

    // Setters
    public void setName(String name) { this.name = name; }
    public void setAge(int age) { this.age = age; }
    public void setSection(String section) { this.section = section; }
    public void setStatus(String status) { this.status = status; }
    public void setDateSubmitted(String dateSubmitted) { this.dateSubmitted = dateSubmitted; }
}
 
