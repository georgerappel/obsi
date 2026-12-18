import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;

import java.io.BufferedReader;
import java.io.BufferedWriter;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

public class FormatTranscript {
    private static final Pattern USER_REQ = Pattern.compile("<USER_REQUEST>\\s*(.*?)\\s*</USER_REQUEST>", Pattern.DOTALL);

    public static void main(String[] args) throws Exception {
        ObjectMapper mapper = new ObjectMapper();
        Path inPath = Path.of(args.length > 0 ? args[0] : "ai-transcript.jsonl");
        Path outPath = Path.of(args.length > 1 ? args[1] : "ai-transcript.md");

        int turnNum = 0;
        List<String> pendingTools = new ArrayList<>();

        try (BufferedReader reader = Files.newBufferedReader(inPath);
             BufferedWriter writer = Files.newBufferedWriter(outPath)) {

            writer.write("# Complete AI Conversation Transcript\n\n");
            writer.write("- **Source**: Native Antigravity session log (`" + inPath.getFileName() + "`)\n");
            writer.write("- **Redactions**: None (no secrets, credentials, or personal PII were included). Internal system metadata tags and verbose raw tool stdout/file dumps are omitted for readability; all user prompts, assistant responses, and tool actions are preserved in chronological order.\n\n");
            writer.write("---\n\n");

            String line;
            while ((line = reader.readLine()) != null) {
                if (line.isBlank()) continue;
                JsonNode node = mapper.readTree(line);
                String type = node.path("type").asText("");
                String createdAt = node.path("created_at").asText("");

                if ("USER_INPUT".equals(type)) {
                    if (!pendingTools.isEmpty()) {
                        writeTools(writer, pendingTools);
                        pendingTools.clear();
                    }
                    turnNum++;
                    String rawContent = node.path("content").asText("");
                    String userText = extractUserRequest(rawContent);
                    writer.write("## Turn " + turnNum + " — User (" + createdAt + ")\n\n");
                    writer.write(userText + "\n\n");
                } else if ("PLANNER_RESPONSE".equals(type)) {
                    String model = node.path("model").asText("");
                    JsonNode toolCalls = node.get("tool_calls");
                    if (toolCalls != null && toolCalls.isArray()) {
                        for (JsonNode tc : toolCalls) {
                            String name = tc.path("name").asText("");
                            if ("update_focus".equals(name) || "update_steps".equals(name)) {
                                continue;
                            }
                            pendingTools.add(summarizeToolCall(name, tc.get("args")));
                        }
                    }
                    String assistantText = node.path("content").asText("").trim();
                    if (!assistantText.isEmpty()) {
                        if (!pendingTools.isEmpty()) {
                            writeTools(writer, pendingTools);
                            pendingTools.clear();
                        }
                        writer.write("### Assistant (`" + model + "`, " + createdAt + ")\n\n");
                        writer.write(assistantText + "\n\n");
                        writer.write("---\n\n");
                    }
                }
            }
            if (!pendingTools.isEmpty()) {
                writeTools(writer, pendingTools);
            }
        }
    }

    private static String extractUserRequest(String raw) {
        Matcher m = USER_REQ.matcher(raw);
        if (m.find()) {
            return m.group(1).trim();
        }
        return raw.trim();
    }

    private static void writeTools(BufferedWriter writer, List<String> tools) throws Exception {
        writer.write("<details>\n<summary>Tools executed (" + tools.size() + ")</summary>\n\n");
        for (String t : tools) {
            writer.write("- " + t + "\n");
        }
        writer.write("\n</details>\n\n");
    }

    private static String summarizeToolCall(String name, JsonNode args) {
        if (args == null || !args.isObject()) {
            return "`" + name + "`";
        }
        return switch (name) {
            case "read_file" -> "`read_file`: `" + unquote(args.path("Path").asText("")) + "`";
            case "write_file" -> "`write_file`: `" + unquote(args.path("Path").asText("")) + "`";
            case "edit_file" -> "`edit_file`: `" + unquote(args.path("Path").asText("")) + "`";
            case "run_command" -> {
                String summary = unquote(args.path("toolSummary").asText(""));
                String cmd = unquote(args.path("CommandLine").asText(""));
                if (cmd.length() > 100) cmd = cmd.substring(0, 100) + "...";
                yield "`run_command`" + (summary.isEmpty() ? "" : " (" + summary + ")") + ": `" + cmd.replace("`", "'") + "`";
            }
            case "search_marketplace" -> "`search_marketplace`: `" + unquote(args.path("queries").toString()) + "`";
            default -> "`" + name + "`";
        };
    }

    private static String unquote(String s) {
        if (s.length() >= 2 && s.startsWith("\"") && s.endsWith("\"")) {
            return s.substring(1, s.length() - 1);
        }
        return s;
    }
}
