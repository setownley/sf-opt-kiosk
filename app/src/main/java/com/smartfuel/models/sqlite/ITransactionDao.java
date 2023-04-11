package com.smartfuel.models.sqlite;

import androidx.room.Dao;
import androidx.room.Insert;
import androidx.room.OnConflictStrategy;
import androidx.room.Query;

import com.smartfuel.models.posmaster.FuelTransaction;
import com.smartfuel.models.posmaster.Order;
import com.smartfuel.models.posmaster.OrderItem;
import com.smartfuel.models.transaction.CardReceipt;
import com.smartfuel.models.transaction.WhiteCardReceipt;

import java.util.List;
@Dao
public interface ITransactionDao {
    @Query("Select t.* from `Transaction` t inner join FuelTransaction ft on t.FuelTransactionId = ft.Id where t.TerminalId = :terminalId and t.Status = :transactionStatus and ft.PumpNumber=:pumpNumber order by t.Time desc LIMIT 1;")
    Transaction getCurrentTransaction(int terminalId, int transactionStatus, int pumpNumber);

    @Query("SELECT " +
            "terminalTransactionId" +
            ", strftime('%Y/%m/%d %H:%M:%S',datetime([time]/1000, 'unixepoch', 'localtime')) as transactionDate " +
            ", PRINTF('%.2f',(finalAmount)/100.00) AS amount " +
            ",0 AS discount " +
            ", TerminalId AS terminalId " +
            ",'PAID' AS paymentType " +
            "FROM `Transaction`"+
            "WHERE " +
            "Exported = 0 " +
            "AND Status = 5 " +
            "AND TerminalId = :posId")
    List<Order> getPosMasterOrders(String posId);

    @Query("SELECT " +
            "t.TerminalTransactionId as TerminalTransactionId," +
            "'FG-' || ft.GradeID AS Barcode, " +
            "'' AS ProductName, " +
            "-1 AS Cost, " +
            "ft.price / 1000.000 as Price, " +
            "ft.volume / 100.00 AS Quantity, " +
            "1 AS Taxable, " +
            "ft.gradeId AS FGID " +
            "FROM " +
            "`Transaction` t " +
            "INNER JOIN " +
            "FuelTransaction ft " +
            "ON " +
            "ft.id = t.fuelTransactionId " +
            "WHERE " +
            "t.TerminalTransactionId IN (:orderId)")
    List<OrderItem> getPosMasterOrderItems(List<String> orderId);

    @Query("SELECT " +
            "ft.ID as Id, " +
            "ft.pumpNumber AS FuelPoint, " +
            "ft.GradeID AS FuelGrade, " +
            "ft.volume / 100.0 AS Quantity, " +
            "ft.price / 10.0 as Price, " +
            "PRINTF(\"%.2f\",(FinalAmount)/100.00) AS Amount, " +
            "strftime('%Y/%m/%d %H:%M:%S',datetime([time]/1000, 'unixepoch', 'localtime')) AS [TransactionDate], " +
            "1 AS Processed " +
            "FROM " +
            "`Transaction` t " +
            "INNER JOIN " +
            "FuelTransaction ft " +
            "ON " +
            "ft.id = t.fuelTransactionId " +
            "WHERE " +
            "t.TerminalTransactionId IN (:orderId)")
    List<FuelTransaction> getPosMasterFuelTransactions(List<String> orderId);

    @Query("SELECT " +
            "t.terminalTransactionId AS OrderId, " +
            "strftime('%Y/%m/%d %H:%M:%S',datetime(t.[time]/1000, 'unixepoch', 'localtime')) AS TransactionDate, " +
            "'PAID' AS PaymentStatus, " +
            "PRINTF('%.2f',(t.finalAmount)/100.00) AS Amount, " +
            "1 AS Processed, " +
            "coalesce(nullif(CardSignature,'null'),ft.whitecardUsername) as CardSignature, " +
            "AccountType, " +
            "coalesce(t.STAN,t.FuelTransactionID) as STAN, " +
            "t.Processor as Processor, " +
            "t.Type as Type " +
            "FROM " +
            "`Transaction` t " +
            " INNER JOIN FuelTransaction ft on t.fuelTransactionId = ft.id " +
            "WHERE " +
            "TerminalTransactionId IN (:orderId)")
    List<com.smartfuel.models.posmaster.Transaction> getPosMasterTransactions(List<String> orderId);

    @Query("Select * from `Transaction` where KioskPublished = 0 and status = 5")
    List<Transaction> getPublishableTransactions();

    @Query("Select * from `Transaction` where id = :transactionId")
    Transaction getTransactionById(long transactionId);


    @Query("select " +
            "c_storename.Value as [StoreName] " +
            ", c_storeaddress.Value as [StoreAddress1] " +
            ", '' as [StoreAddress2] " +
            ", c_storecity.Value as [StoreCity] " +
            ", c_storestate.Value as [StoreState]" +
            ", c_storepostcode.Value as [StorePostalCode]" +
            ", c_storeabn.Value as [StoreABN]" +
            ", c_kioskname.Value as [KioskName]" +
            ", t.TerminalTransactionId as [TransactionNumberDetail]" +
            ", strftime('%Y/%m/%d %H:%M:%S',datetime(t.time/1000, 'unixepoch', 'localtime')) as [TransactionDateTime]" +
            ", PRINTF('$%.2f',(t.FinalAmount)/100.00) as  [TransactionTotalAmount]" +
            ", PRINTF('$%.2f',(((t.FinalAmount)/100.00)/11)) as [TransactionGSTAmount]" +
            ", t.Status as [TransactionStatus]" +
            ", t.hostResponse as [HostResponse]" +
            ", t.responseCode as [HostResponseCode]" +
            ", t.Type as [TransactionType]" +
            ", 'AUD' as [TransactionCurrency]" +
            ", ft.TransSeqNumber as [FuelTransactionNumber]" +
            ", c_grade.[value] as [FuelGradeName]" +
            ", printf('%.2fL',(ft.Volume/100.00)) as [FuelVolume]" +
            ", PRINTF('$%.2f',(ft.Money/100.00)) as [FuelValue]" +
            ", ft.PumpNumber as [FuelPumpNumber]" +
            ", PRINTF('%.1f¢/L',(ft.Price/10)) as [FuelPricePerLitre]" +
            ", ft.WhitecardAccountName as [AccountName]\n" +
            ", ft.WhitecardUsername as [AccountUser]\n" +
            ", ft.WhitecardAccountEmail as [AccountEmailAddress]\n" +
            ", ft.VehicleRegistration as [VehicleRegistration]\n" +
            ", ft.VehicleOdometer as [VehicleOdometer]\n" +
            ", 'Thank You!' as [InvoiceFooter]" +
            "from `Transaction` t " +
            "left join FuelTransaction ft on t.FuelTransactionID = ft.id" +
            " join Configuration c_grade on ('FG_' || ft.GradeID) = c_grade.name" +
            " join Configuration c_storename on c_storename.name = 'store_name'" +
            "left join Configuration c_storeaddress on c_storeaddress.name = 'store_address_1'" +
            "left join Configuration c_storecity on c_storecity.name = 'store_city'" +
            "left join Configuration c_storestate on c_storestate.name = 'store_state'" +
            "left join Configuration c_storepostcode on c_storepostcode.name = 'store_postcode'" +
            "left join Configuration c_storeabn on c_storeabn.name = 'store_abn'" +
            "left join Configuration c_kioskname on c_kioskname.name = 'kiosk_name'" +
            "where t.Status = 5 and ft.WhitecardUserId = :whitecardUserId Order by t.Id desc limit 1")
    List<WhiteCardReceipt> getWhiteCardReceiptData(String whitecardUserId);

    @Query("select " +
            "c_storename.Value as [StoreName] " +
            ", c_storeaddress.Value as [StoreAddress1] " +
            ", '' as [StoreAddress2] " +
            ", c_storecity.Value as [StoreCity] " +
            ", c_storestate.Value as [StoreState]" +
            ", c_storepostcode.Value as [StorePostalCode]" +
            ", c_storeabn.Value as [StoreABN]" +
            ", c_kioskname.Value as [KioskName]" +
            ", t.TerminalTransactionId as [TransactionNumberDetail]" +
            ", strftime('%Y/%m/%d %H:%M:%S',datetime(t.time/1000, 'unixepoch', 'localtime')) as [TransactionDateTime]" +
            ", PRINTF('$%.2f',(t.FinalAmount)/100.00) as  [TransactionTotalAmount]" +
            ", PRINTF('$%.2f',(((t.FinalAmount)/100.00)/11)) as [TransactionGSTAmount]" +
            ", t.Status as [TransactionStatus]" +
            ", t.hostResponse as [HostResponse]" +
            ", t.responseCode as [HostResponseCode]" +
            ", t.stan as [TransactionSTAN]" +
            ", t.Type as [TransactionType]" +
            ", 'AUD' as [TransactionCurrency]" +
            ", ft.TransSeqNumber as [FuelTransactionNumber]" +
            ", c_grade.[value] as [FuelGradeName]" +
            ", printf('%.2fL',(ft.Volume/100.00)) as [FuelVolume]" +
            ", PRINTF('$%.2f',(ft.Money/100.00)) as [FuelValue]" +
            ", ft.PumpNumber as [FuelPumpNumber]" +
            ", PRINTF('%.1f¢/L',(ft.Price/10)) as [FuelPricePerLitre]" +
            ", 'Thank You!' as [InvoiceFooter]" +
            "from `Transaction` t " +
            " left join FuelTransaction ft on t.FuelTransactionID = ft.id" +
            " left join Configuration c_grade on ('FG_' || ft.GradeID) = c_grade.name" +
            " join Configuration c_storename on c_storename.name = 'store_name'" +
            " left join Configuration c_storeaddress on c_storeaddress.name = 'store_address_1'" +
            " left join Configuration c_storecity on c_storecity.name = 'store_city'" +
            " left join Configuration c_storestate on c_storestate.name = 'store_state'" +
            " left join Configuration c_storepostcode on c_storepostcode.name = 'store_postcode'" +
            " left join Configuration c_storeabn on c_storeabn.name = 'store_abn'" +
            " left join Configuration c_kioskname on c_kioskname.name = 'kiosk_name'" +
            " where t.cardSignature = :cardSignature Order by t.Id desc limit 1")
    List<CardReceipt> getCardReceiptData(String cardSignature);
    @Query("UPDATE `transaction` set Exported = 1 where terminalTransactionId in (:terminalTransactionIds)")
    void updateTransactionExportStatus(List<String> terminalTransactionIds);
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    long upsertTransaction(Transaction paramTransaction);
}
