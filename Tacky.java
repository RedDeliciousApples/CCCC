import java.lang.classfile.Instruction;
import java.util.List;
import java.util.function.UnaryOperator;


    //program = Program(function_definition)
    // function_definition = Function(identifier,  instruction* body)
    // instruction = Return(val) | Unary(unary_operator, val src, val dst)
    // val = Constant(int) | Var(identifier)
    // unary_operator = Complement | Negate


    //pseudocode to convert one node
    /*emit_tacky(e, instructions):
    match e with
   | Constant(c) ->
        return  Constant(c)
    | Unary(op, inner) ->
        src = emit_tacky(inner, instructions)
        dst_name = make_temporary()
        dst = Var(dst_name)
        tacky_op = convert_unop(op)
        instructions.append(Unary(tacky_op, src, dst))
        return dst */

public sealed interface Tacky {
    record Program(FunctionDefinition function) implements Tacky {}
    record FunctionDefinition(String name, List<Instruction> body) implements Tacky {}
    sealed interface Instruction extends Tacky {}
    record Return(Val value) implements Instruction {}
    record Unary(UnaryOperator operator, Val src, Val dst) implements Instruction {}
    sealed interface Val extends Tacky {}
    record Constant(int value) implements Val {}
    record Var(String name) implements Val {}
    enum UnaryOperator {COMPLEMENT, NEGATE}
}

