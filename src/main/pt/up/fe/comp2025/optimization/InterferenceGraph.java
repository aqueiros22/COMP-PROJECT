package pt.up.fe.comp2025.optimization;

import org.specs.comp.ollir.Method;
import org.specs.comp.ollir.inst.Instruction;

import java.util.*;

/**
 * Implementation of interference graph for register allocation.
 */
public class InterferenceGraph {
    private final Map<String, Set<String>> graph = new HashMap<>();
    private final LivenessAnalysis livenessAnalysis;
    
    public InterferenceGraph(Method method) {
        // Perform liveness analysis
        this.livenessAnalysis = new LivenessAnalysis(method);
        buildGraph();
    }
    
    /**
     * Builds the interference graph based on liveness analysis.
     * Two variables interfere if one is live at the point where the other is defined.
     */
    private void buildGraph() {
        List<Instruction> instructions = livenessAnalysis.getInstructions();
        
        // Initialize graph nodes for all variables
        Set<String> allVariables = getAllVariables();
        for (String var : allVariables) {
            graph.put(var, new HashSet<>());
        }
        
        // For each instruction, add interference edges
        for (Instruction inst : instructions) {
            // Variables defined in this instruction
            Set<String> defVars = livenessAnalysis.getDef().get(inst);
            
            // Variables live out of this instruction
            Set<String> liveOutVars = livenessAnalysis.getOut().get(inst);
            
            // Each defined variable interferes with every live-out variable
            for (String defVar : defVars) {
                for (String liveVar : liveOutVars) {
                    // Skip if same variable or if liveVar is in def set
                    if (!defVar.equals(liveVar) && !defVars.contains(liveVar)) {
                        // Add bidirectional interference
                        graph.get(defVar).add(liveVar);
                        graph.get(liveVar).add(defVar);
                    }
                }
            }
        }
    }
    
    /**
     * Gets all variables mentioned in the liveness analysis.
     */
    private Set<String> getAllVariables() {
        Set<String> variables = new HashSet<>();
        
        // Collect variables from all def and use sets
        for (Instruction inst : livenessAnalysis.getInstructions()) {
            variables.addAll(livenessAnalysis.getDef().get(inst));
            variables.addAll(livenessAnalysis.getUse().get(inst));
        }
        
        return variables;
    }
    
    /**
     * Get the set of nodes that interfere with the given variable
     */
    public Set<String> getInterferences(String variable) {
        return graph.getOrDefault(variable, Collections.emptySet());
    }
    
    /**
     * Get the degree (number of interferences) for a variable
     */
    public int getDegree(String variable) {
        return getInterferences(variable).size();
    }
    
    /**
     * Get all variables in the graph
     */
    public Set<String> getVariables() {
        return graph.keySet();
    }
    
    /**
     * Print the interference graph for debugging
     */
    public void printGraph() {
        System.out.println("===== INTERFERENCE GRAPH =====");
        for (String var : graph.keySet()) {
            System.out.println(var + " -> " + graph.get(var));
        }
        System.out.println("=============================");
    }
} 