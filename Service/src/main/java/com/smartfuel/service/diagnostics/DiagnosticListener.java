package com.smartfuel.service.diagnostics;

public interface DiagnosticListener {
    void onStopDetected(String tag);
    void onReestablishing(String tag, int attempt);
    void onRestored(String tag);
}
