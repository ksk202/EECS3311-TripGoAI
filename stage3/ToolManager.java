package com.tripgoai;

import java.util.HashMap;
import java.util.Map;
import java.util.function.Supplier;

public class ToolManager {

    private final Map<String, TravelTool> tools = new HashMap<>();
    private final ExecutionObserver observer;

    @FunctionalInterface
    interface ExecutionObserver {
        TravelTool.Execution observe(String toolName, int inputLength,
                                     Supplier<TravelTool.Execution> execute);
    }

    public ToolManager() {
        this(null);
    }

    ToolManager(ExecutionObserver observer) {
        this.observer = observer;
    }

    public void registerTool(TravelTool tool) {
        tools.put(tool.getName(), tool);
    }

    public String executeTool(String toolName, String input) {
        TravelTool tool = tools.get(toolName);

        if (tool == null) {
            return "Tool not found: " + toolName;
        }

        if (observer == null) {
            return tool.execute(input);
        }
        return observe(toolName, input, tool).text();
    }

    TravelTool.Execution executeWithOutcome(String toolName, String input) {
        TravelTool tool = tools.get(toolName);
        if (tool == null) {
            return TravelTool.Execution.of("Tool not found: " + toolName, TravelTool.Outcome.NOT_CONFIGURED);
        }
        return observer == null ? tool.executeWithOutcome(input) : observe(toolName, input, tool);
    }

    private TravelTool.Execution observe(String toolName, String input, TravelTool tool) {
        int inputLength = input == null ? 0 : input.strip().length();
        return observer.observe(toolName, inputLength, () -> tool.executeWithOutcome(input));
    }

    boolean hasTool(String toolName) {
        return tools.containsKey(toolName);
    }

    public int getToolCount() {
        return tools.size();
    }
}