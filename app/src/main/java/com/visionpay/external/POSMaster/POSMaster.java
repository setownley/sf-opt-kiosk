package com.visionpay.external.POSMaster;

import static org.apache.commons.net.util.Base64.*;

import static java.lang.System.*;

import android.util.Log;

import androidx.annotation.NonNull;

import org.apache.commons.net.ftp.FTP;
import org.apache.commons.net.ftp.FTPClient;

import java.io.BufferedInputStream;
import java.io.BufferedOutputStream;
import java.io.BufferedReader;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileNotFoundException;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.MalformedURLException;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.Vector;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;
import java.util.zip.ZipOutputStream;

public class POSMaster implements IPOSMaster {
    private final String host;
    private final String storeId;
    private final String username;
    private final String password;
    private final byte[] encodedAuth;


    public POSMaster(String Host, String StoreId, String Username, String Password) throws MalformedURLException {
        this.host = Host;
        this.storeId = StoreId;
        this.username = Username;
        this.password = Password;
        String auth = Username + ":" + Password;
        encodedAuth = encodeBase64(auth.getBytes(StandardCharsets.UTF_8));
    }

    private void VectorToCsv(String filename, @NonNull Vector<Vector<String>> data) {
        FileOutputStream file = null;
        try {
            file = new FileOutputStream(filename);
            for (Vector<String> row : data) {
                for (String cell : row) {
                    String output = cell + ",";
                    file.write(output.getBytes(StandardCharsets.UTF_8));
                }
            }
            file.flush();
            file.close();
        } catch (IOException e) {
            e.printStackTrace();
        }
    }

    private String CompressFile(Vector<String> filename) {
        String zipFileName = Instant.now().toString() + ".zip";
        boolean success = true;
        try {
            Integer BUFFER = 1024;
            BufferedInputStream origin = null;
            FileOutputStream dest = new FileOutputStream(zipFileName);
            ZipOutputStream out = new ZipOutputStream(new BufferedOutputStream(
                    dest));
            byte data[] = new byte[BUFFER];

            for (String _file : filename) {
                Log.v("Compress", "Adding: " + _file);
                FileInputStream fi = new FileInputStream(_file);
                origin = new BufferedInputStream(fi, BUFFER);

                ZipEntry entry = new ZipEntry(_file.substring(_file.lastIndexOf("/") + 1));
                out.putNextEntry(entry);
                int count;

                while ((count = origin.read(data, 0, BUFFER)) != -1) {
                    out.write(data, 0, count);
                }
                origin.close();
            }

            out.close();
        } catch (Exception e) {
            e.printStackTrace();
        }
        return success ? zipFileName : "";
    }

    @NonNull
    private Vector<String> Decompress(String zipFile) {
        Vector<String> files = new Vector<String>();
        String _targetLocation = "//workspace//";
        try {
            FileInputStream fin = new FileInputStream(zipFile);
            ZipInputStream zin = new ZipInputStream(fin);
            ZipEntry ze = null;
            while ((ze = zin.getNextEntry()) != null) {

                //create dir if required while unzipping
                if (ze.isDirectory()) {
                    //dirChecker(ze.getName());
                } else {
                    FileOutputStream fout = new FileOutputStream(_targetLocation + ze.getName());
                    for (int c = zin.read(); c != -1; c = zin.read()) {
                        fout.write(c);
                        files.addElement(ze.getName());
                    }
                    zin.closeEntry();
                    fout.close();
                }

            }
            zin.close();
        } catch (Exception e) {
            out.println(e);
        }
        return files;
    }

    private boolean UploadFile(String filename) {
        FTPClient posmasterFtpClient = null;
        boolean result = false;
        try {
            posmasterFtpClient = new FTPClient();
            posmasterFtpClient.connect(this.host);

            if (posmasterFtpClient.login(this.username, this.password)) {
                posmasterFtpClient.enterLocalPassiveMode(); // important!
                posmasterFtpClient.setFileType(FTP.ASCII_FILE_TYPE);
                String data = "/sdcard/" + filename;

                FileInputStream in = new FileInputStream(new File(data));
                result = posmasterFtpClient.storeFile("/" + filename, in);
                in.close();
                if (result) Log.v("upload result", "succeeded");
                posmasterFtpClient.logout();
                posmasterFtpClient.disconnect();
            }
        } catch (Exception e) {
            e.printStackTrace();
        }
        return result;

    }

    @Override
    public Vector<String> HeartBeat() {
        Vector<String> files = new Vector<String>();
        String dir = "";
        String zipFile = String.format("%stemp_catalog.zip", dir);
        HttpURLConnection POSMasterConnection = null;
        try {
            URL syncURL = new URL(String.format("https://%s/api/Synchronizer/heartbeat/%s", this.host, this.storeId));
            POSMasterConnection = (HttpURLConnection) syncURL.openConnection();
            POSMasterConnection.setRequestMethod("GET");
            POSMasterConnection.setRequestProperty("Authorization","Basic " + new String(encodedAuth));
            POSMasterConnection.setChunkedStreamingMode(0);
            POSMasterConnection.setDoOutput(true);

            int responseCode = POSMasterConnection.getResponseCode();
            if (responseCode >  200) {
                throw new IOException("Invalid response from server: " + responseCode);
            }
            File fp = new File(zipFile);
            fp.setWritable(true);

            BufferedReader rd = new BufferedReader(new InputStreamReader(
                    POSMasterConnection.getInputStream()));
            BufferedOutputStream out = new BufferedOutputStream(new FileOutputStream(fp.getName()));
            String line;
            while ((line = rd.readLine()) != null) {
                out.write(line.getBytes(StandardCharsets.UTF_8));
            }
            rd.close();
            out.flush();
            out.close();
            files = Decompress(zipFile);
        }
        catch (MalformedURLException e) {
            e.printStackTrace();
        } catch (IOException e) {
            e.printStackTrace();
        }
        finally {
            if (POSMasterConnection != null) {
                POSMasterConnection.disconnect();
            }
        }
        return files;
    }

    @Override
    public void CatalogApplied(String CatalogId, String CatalogType) {
        HttpURLConnection POSMasterConnection = null;
        String Id = "\"" + CatalogId + "\"";
        try {
            URL syncURL = new URL(String.format("https://%s/api/Synchronizer/file_downloaded/%s/%s", this.host, this.storeId, CatalogType));

            POSMasterConnection = (HttpURLConnection) syncURL.openConnection();
            POSMasterConnection.setDoOutput(true);
            POSMasterConnection.setFixedLengthStreamingMode(Id.length());
            POSMasterConnection.setRequestMethod("POST");
            POSMasterConnection.setRequestProperty("Authorization","Basic " + new String(encodedAuth));
            POSMasterConnection.setRequestProperty("Content-Type", "application/json");
            POSMasterConnection.setDoOutput(true);
            OutputStream out = new BufferedOutputStream(POSMasterConnection.getOutputStream());
            out.write(Id.getBytes(StandardCharsets.UTF_8));
            POSMasterConnection.connect();
            if (POSMasterConnection.getResponseCode() != HttpURLConnection.HTTP_OK)
            {
                err.println(String.format("Failed to apply catalog: %s", POSMasterConnection.getResponseCode()));
            }
        } catch (IOException e) {
            err.println(String.format("Failed to apply catalog: %s", e.getMessage()));
        }

    }

    @Override
    public boolean UploadTransaction(Vector<Vector<String>> Orders, Vector<Vector<String>> OrderItems, Vector<Vector<String>> Transactions, Vector<Vector<String>> FuelTransactions) {
        boolean result = false;
        Vector<String> files = new Vector<String>(5);
        String dir = "/SDCard/";
        String filename = String.format("%s","evenlope.txt",dir);
        try {
            FileOutputStream fos = new FileOutputStream(filename);
            String line = String.format("\r\n%s\r\n", this.storeId);
            fos.write(line.getBytes(StandardCharsets.UTF_8));
            fos.flush();
            fos.close();
            files.add(filename);

            filename = String.format("%sOrders.csv",dir);
            VectorToCsv(filename,Orders);
            files.add(filename);

            filename = String.format("%OrderItems.csv",dir);
            VectorToCsv(filename,OrderItems);
            files.add(filename);

            filename = String.format("%Transactions.csv",dir);
            VectorToCsv(filename,Transactions);
            files.add(filename);

            filename = String.format("%FuelTransactions.csv",dir);
            VectorToCsv(filename,FuelTransactions);
            files.add(filename);

            String zipFile = CompressFile(files);
            if(zipFile.length() !=0){
                result = UploadFile(zipFile);
                File zip = new File(zipFile);
                zip.delete();
            }
        } catch (FileNotFoundException e) {
            e.printStackTrace();
        } catch (IOException e) {
            e.printStackTrace();
        }
        return result;
    }

}
