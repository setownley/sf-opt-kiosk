package com.smartfuel.service.logger;

import android.content.Context;
import android.util.Log;

import java.io.BufferedReader;
import java.io.File;
import java.io.FileOutputStream;
import java.io.FileReader;
import java.io.IOException;
import java.io.OutputStreamWriter;
import java.io.PrintWriter;
import java.io.StringWriter;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;

public class LogcatReader {

    private Context context;
    private static final String LOG_FILE_NAME = "log.txt";
    private static final long MAX_LOG_FILE_SIZE = 5 * 1024 * 1024; // 5 MB limit
    private static final long MAX_EMAIL_LOG_SIZE = 2 * 1024 * 1024; // 2 MB for email content

    public LogcatReader(Context context) {
        this.context = context;
    }

    public String readAppLogs() {
        /*StringBuilder log = new StringBuilder();
        try {
            Process process = Runtime.getRuntime().exec("logcat -d");

            BufferedReader bufferedReader = new BufferedReader(
                    new InputStreamReader(process.getInputStream()));

            String line;
            while ((line = bufferedReader.readLine()) != null) {
                if (line.contains(context.getPackageName())) {
                    log.append(line).append("\n");
                }
            }
        } catch (IOException e) {
            e.printStackTrace();
        }
        return log.toString();*/
        try {
            File logFile = getLogFile();
            long fileSize = logFile.length();
            Log.i("LogcatReader", "readAppLogs: Log file size = " + (fileSize / 1024) + " KB");

            if (fileSize > MAX_EMAIL_LOG_SIZE) {
                Log.w("LogcatReader", "readAppLogs: Log file is too large (" + (fileSize / 1024 / 1024) + " MB), reading last portion only");
                return readLastPortionOfFile(logFile, MAX_EMAIL_LOG_SIZE);
            }

            return readFromFile(logFile);
        } catch (IOException e) {
            Log.e("LogcatReader", "readAppLogs: Failed to read log file", e);
            e.printStackTrace();
        }
        return "";
    }

    public void add(Level level, String tag,
                      String message, Throwable throwable){
        Thread thread = new Thread(() -> {
            CustomLogcat c = new CustomLogcat(new Date(), tag, message, level, throwable);
            try {
                String log = c + "\n";
                writeLogToFile(log);
            } catch (IOException e) {
                e.printStackTrace();
            }
        });
        thread.start();
    }

    private void writeLogToFile(String log) throws IOException {
        synchronized (this) {
            File logFile = getLogFile();

            // Check if file is getting too large and rotate if needed
            if (logFile.exists() && logFile.length() > MAX_LOG_FILE_SIZE) {
                Log.w("LogcatReader", "writeLogToFile: Log file exceeded max size (" + (logFile.length() / 1024 / 1024) + " MB), rotating log file");
                // Rename current log to backup
                File backupFile = new File(logFile.getParent(), LOG_FILE_NAME + ".bak");
                if (backupFile.exists()) {
                    backupFile.delete();
                }
                logFile.renameTo(backupFile);
                logFile = new File(logFile.getParent(), LOG_FILE_NAME);
            }

            FileOutputStream fileOutputStream = new FileOutputStream(logFile, true);
            OutputStreamWriter outputStreamWriter = new OutputStreamWriter(fileOutputStream);

            outputStreamWriter.append(log);
            outputStreamWriter.close();
        }
    }

    private String readFromFile(File file) throws IOException {
        synchronized (this) {
            StringBuilder stringBuilder = new StringBuilder();

            FileReader fileReader = new FileReader(file);
            BufferedReader bufferedReader = new BufferedReader(fileReader);

            String line;
            while ((line = bufferedReader.readLine()) != null) {
                stringBuilder.append(line).append("\n");
            }

            bufferedReader.close();
            return stringBuilder.toString();
        }
    }

    private String readLastPortionOfFile(File file, long maxSize) throws IOException {
        synchronized (this) {
            StringBuilder stringBuilder = new StringBuilder();

            FileReader fileReader = new FileReader(file);
            BufferedReader bufferedReader = new BufferedReader(fileReader);

            // Read all lines into a list to get the last portion
            java.util.List<String> lines = new java.util.ArrayList<>();
            String line;
            while ((line = bufferedReader.readLine()) != null) {
                lines.add(line);
            }
            bufferedReader.close();

            // Build string from the end, stopping when we reach maxSize
            long currentSize = 0;
            for (int i = lines.size() - 1; i >= 0; i--) {
                String logLine = lines.get(i) + "\n";
                currentSize += logLine.length();
                if (currentSize > maxSize) {
                    stringBuilder.insert(0, "[... log truncated ...]\n");
                    break;
                }
                stringBuilder.insert(0, logLine);
            }

            return stringBuilder.toString();
        }
    }

    private File getLogFile() throws IOException {
        File databasePath = context.getDatabasePath("opt-db");
        String logFilePath = databasePath.getParent() + File.separator + LOG_FILE_NAME;
        return deleteOldLogs(logFilePath);
    }

    private File deleteOldLogs(String logFilePath) {
        File logFile = new File(logFilePath);
        String currentDate = new SimpleDateFormat("yyyy-MM-dd", Locale.getDefault()).format(new Date());

        if (logFile.exists()) {
            String logFileDate = new SimpleDateFormat("yyyy-MM-dd", Locale.getDefault()).format(logFile.lastModified());
            if (!currentDate.equals(logFileDate)) {
                logFile.delete();
            }
        }
        return new File(logFilePath);
    }

    public enum Level {
        INFO,
        ERROR,
        DEBUG,
        WARNING,
        VERBOSE
    }

    private static class CustomLogcat{
        private Date date;
        private String tag;
        private String message;
        private Level level;
        private Throwable throwable;

        private static final String pattern = "dd-MM-yyyy HH:mm:ss";
        private final SimpleDateFormat simpleDateFormat = new SimpleDateFormat(pattern);

        public CustomLogcat(Date date,
                            String tag,
                            String message,
                            Level level,
                            Throwable throwable){
            this.date = date;
            this.tag = tag;
            this.message = message;
            this.level = level;
            this.throwable = throwable;
        }

        @Override
        public String toString(){
            String ret = simpleDateFormat.format(date) + "\t" + tag + "\t";
            ret += "<span style=\"color: " + getColor(level) + ";\">";
            ret += getLevel(level) + ((message != null && !message.isEmpty()) ? "\t" + message : "") + (throwable != null ? "\t" + getStackTrace(throwable) : "");
            ret += "</span>";
            return ret;
        }

        private String getStackTrace(Throwable e){
            StringWriter sw = new StringWriter();
            PrintWriter pw = new PrintWriter(sw);
            e.printStackTrace(pw);
            return sw.toString();
        }

        private String getLevel(Level level){
            switch (level){
                case INFO:
                    return "I";
                case DEBUG:
                    return "D";
                case ERROR:
                    return "E";
                case WARNING:
                    return "W";
                case VERBOSE:
                    return "V";
                default:
                    return "";
            }
        }

        private String getColor(Level level){
            switch (level){
                case INFO:
                    return "lightblue";
                case DEBUG:
                    return "green";
                case ERROR:
                    return "red";
                case WARNING:
                    return "yellow";
                case VERBOSE:
                    return "black";
                default:
                    return "";
            }
        }
    }
}
