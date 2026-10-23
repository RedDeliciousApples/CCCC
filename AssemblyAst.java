import java.util.List;
/* implements this ASDL:
 program = Program(function_definition)
function_definition = Function(identifier name, instruction* instructions)
instruction = Mov(operand src, operand dst) | Ret
operand = Imm(int) | Register */
public sealed interface AssemblyAst {
    record Program(FunctionDefinition function) implements AssemblyAst {}
    record FunctionDefinition(String name, List<Instruction> instructions) implements AssemblyAst {}

    sealed interface Instruction extends AssemblyAst {}
    record Mov(Operand src, Operand dest) implements Instruction {}
    record Ret() implements Instruction {}

    sealed interface Operand extends AssemblyAst {}
    record Imm(int value) implements Operand {}
    record Register(String name) implements Operand {}
}
