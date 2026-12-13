package com.doesaegim.setting;

public record SettingResponse(
        boolean configured,
        String studyFolderPath,
        String projectPath,
        ClaudeCodeInfo claudeCode) {

    public record ClaudeCodeInfo(boolean installed, String version) {
    }
}
