package com.smartfuel;

import com.smartfuel.models.transaction.WhiteCardReceipt;
import com.smartfuel.models.transaction.WhiteCardReceiptTemplate;
import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;

public class ReceiptsManager {
    public static List<String> getReceiptData(List<WhiteCardReceipt> whitecardReceiptList) {
        ArrayList<String> arrayList = new ArrayList();
        try {
            Iterator<WhiteCardReceipt> iterator = whitecardReceiptList.iterator();
            while (iterator.hasNext())
                arrayList.add(WhiteCardReceiptTemplate.getWhitecardReceipt(iterator.next()));
            return arrayList;
        } catch (Exception exception) {
            throw exception;
        }
    }
}
