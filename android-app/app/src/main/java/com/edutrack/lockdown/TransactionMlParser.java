package com.edutrack.lockdown;

import java.util.HashMap;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

public final class TransactionMlParser {
    private static final Map<String, Double> MODEL_WEIGHTS = new HashMap<>();

    static {
        // Positive transaction tokens
        MODEL_WEIGHTS.put("rs", 1.5);
        MODEL_WEIGHTS.put("inr", 1.5);
        MODEL_WEIGHTS.put("₹", 1.5);
        MODEL_WEIGHTS.put("debited", 2.0);
        MODEL_WEIGHTS.put("credited", 2.0);
        MODEL_WEIGHTS.put("spent", 1.5);
        MODEL_WEIGHTS.put("paid", 1.5);
        MODEL_WEIGHTS.put("sent", 1.2);
        MODEL_WEIGHTS.put("received", 1.2);
        MODEL_WEIGHTS.put("transferred", 1.5);
        MODEL_WEIGHTS.put("withdrawn", 1.8);
        MODEL_WEIGHTS.put("txn", 1.0);
        MODEL_WEIGHTS.put("vpa", 1.2);
        MODEL_WEIGHTS.put("upi", 1.2);
        MODEL_WEIGHTS.put("a/c", 1.0);
        MODEL_WEIGHTS.put("acct", 1.0);
        MODEL_WEIGHTS.put("bank", 0.5);

        // Negative non-transaction tokens (OTP/marketing/spam spam controls)
        MODEL_WEIGHTS.put("otp", -2.5);
        MODEL_WEIGHTS.put("verification", -2.0);
        MODEL_WEIGHTS.put("code", -1.5);
        MODEL_WEIGHTS.put("win", -1.0);
        MODEL_WEIGHTS.put("offer", -1.0);
        MODEL_WEIGHTS.put("discount", -1.0);
        MODEL_WEIGHTS.put("congratulations", -1.5);
        MODEL_WEIGHTS.put("reward", -1.0);
    }

    private TransactionMlParser() {
    }

    public static Transaction parse(String body) {
        if (body == null || body.trim().isEmpty()) {
            return null;
        }

        String normalized = body.toLowerCase();
        double score = 0.0;
        String[] tokens = normalized.split("[^a-zA-Z0-9₹/]+");

        for (String token : tokens) {
            Double weight = MODEL_WEIGHTS.get(token);
            if (weight != null) {
                score += weight;
            }
        }

        // Must pass threshold to be considered a transaction notification
        if (score < 2.0) {
            return null;
        }

        double amount = extractAmount(body);
        if (amount <= 0.0) {
            return null;
        }

        String type = classifyType(normalized);
        String details = extractMerchantAndBank(body, normalized);

        return new Transaction(amount, type, details);
    }

    private static double extractAmount(String body) {
        // Regex patterns for Indian currency, matching: Rs. 500, Rs 500, INR 500, ₹500, etc.
        String regex = "(?i)(?:rs|inr|₹|inr\\.)\\.?\\s*([\\d,]+(?:\\.\\d{1,2})?)";
        Pattern pattern = Pattern.compile(regex);
        Matcher matcher = pattern.matcher(body);
        if (matcher.find()) {
            try {
                String amountStr = matcher.group(1).replace(",", "");
                return Double.parseDouble(amountStr);
            } catch (Exception ignored) {
            }
        }
        return 0.0;
    }

    private static String classifyType(String normalized) {
        // Classify debit vs credit
        int debitScore = 0;
        int creditScore = 0;

        if (normalized.contains("debited") || normalized.contains("withdrawn") || normalized.contains("spent")
                || normalized.contains("paid") || normalized.contains("sent") || normalized.contains("transferred")
                || normalized.contains("charged")) {
            debitScore += 2;
        }
        if (normalized.contains("credited") || normalized.contains("received") || normalized.contains("refunded")
                || normalized.contains("added to a/c") || normalized.contains("deposited")) {
            creditScore += 2;
        }

        return debitScore >= creditScore ? "debit" : "credit";
    }

    private static String extractMerchantAndBank(String body, String normalized) {
        String merchant = "";
        String bank = "";

        // 1. Try to extract merchant/payee
        String[] payPatterns = {
                "(?i)(?:paid\\s+to|sent\\s+to|transfer\\s+to|spent\\s+on|at|to\\s+vpa)\\s+([^\\d,;\\.]+)",
                "(?i)(?:info:\\s*p2p|merchant:)\\s*([^\\d,;\\.]+)"
        };

        for (String patternStr : payPatterns) {
            Pattern pattern = Pattern.compile(patternStr);
            Matcher matcher = pattern.matcher(body);
            if (matcher.find()) {
                merchant = matcher.group(1).trim();
                // Clean merchant label
                merchant = merchant.replaceAll("(?i)(?:debited|credited|from|ref|txn|for|using|with|via).*", "").trim();
                break;
            }
        }

        // 2. Try to extract Bank/Account
        String[] bankWords = {"sbi", "hdfc", "icici", "axis", "pnb", "bob", "paytm", "phonepe", "yono", "bhim"};
        for (String word : bankWords) {
            if (normalized.contains(word)) {
                bank = word.toUpperCase();
                break;
            }
        }

        // If merchant is not found, extract a short snippet from the SMS
        if (merchant.isEmpty()) {
            merchant = "SMS Transaction";
        }

        if (!bank.isEmpty()) {
            return merchant + " (" + bank + ")";
        }
        return merchant;
    }

    public static final class Transaction {
        public final double amount;
        public final String type;
        public final String details;
        public final long timestamp;

        public Transaction(double amount, String type, String details) {
            this.amount = amount;
            this.type = type;
            this.details = details;
            this.timestamp = System.currentTimeMillis();
        }
    }
}
