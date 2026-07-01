package com.edutrack.lockdown;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.os.Bundle;
import android.telephony.SmsMessage;

public final class SmsReceiver extends BroadcastReceiver {
    @Override
    public void onReceive(Context context, Intent intent) {
        if (!"android.provider.Telephony.SMS_RECEIVED".equals(intent.getAction())) {
            return;
        }
        Bundle bundle = intent.getExtras();
        if (bundle == null) return;
        try {
            Object[] pdus = (Object[]) bundle.get("pdus");
            if (pdus == null) return;
            String format = bundle.getString("format");
            for (Object pdu : pdus) {
                SmsMessage message = SmsMessage.createFromPdu((byte[]) pdu, format);
                if (message == null) continue;
                String sender = message.getDisplayOriginatingAddress();
                String body = message.getDisplayMessageBody();
                
                TransactionMlParser.Transaction tx = TransactionMlParser.parse(body);
                if (tx != null) {
                    String finalDetails = tx.details;
                    if ("SMS Transaction".equals(finalDetails) && sender != null) {
                        finalDetails = "SMS from " + sender;
                    } else if (sender != null) {
                        finalDetails = finalDetails + " (from " + sender + ")";
                    }
                    AppConfig.saveSmsTransaction(context, tx.amount, tx.type, finalDetails, tx.timestamp);
                }
            }
        } catch (Exception ignored) {
        }
    }
}
