package com.doesaegim.setting.dto;

public record SettingResponse(
        boolean configured,
        String studyFolderPath,
        String projectPath,
        ClaudeCodeInfo claudeCode) {

    public record ClaudeCodeInfo(boolean installed, String version) {
    }
}
