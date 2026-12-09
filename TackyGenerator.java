import java.util.ArrayList;
import java.util.List;

final class TackyGenerator {
    private int nextTemporary = 0;

    Tacky.Program generate(Ast.Program program) { return new Tacky.Program(convertFunction(program.function())); }

    private Tacky.FunctionDefinition convertFunction(Ast.FunctionDefinition function) {
        List<Tacky.Instruction> body = new ArrayList<>();
        emitStatement(function.body(), body);
        return new Tacky.FunctionDefinition(function.name(), body);
    }

    private void emitStatement(Ast.Statement statement, List<Tacky.Instruction> out) { 
        switch (statement) {
            case Ast.Return r -> {
                Tacky.Val value = emitExp(r.exp(), out);
                out.add(new Tacky.Return(value));
            }
        }
    }

    private Tacky.Val emitExp(Ast.Exp exp, List<Tacky.Instruction> out) {
        return switch (exp) {
            case Ast.Constant c -> new Tacky.Constant(c.value());
            case Ast.Complement c -> emitUnary(Tacky.UnaryOperator.COMPLEMENT, c.exp(), out);
            case Ast.Negate n -> emitUnary(Tacky.UnaryOperator.NEGATE, n.exp(), out);
        };
     }

     private Tacky.Val emitUnary(Tacky.UnaryOperator op, Ast.Exp inner, List<Tacky.Instruction> out) {
         Tacky.Val src = emitExp(inner, out);
         Tacky.Var dst = new Tacky.Var("tmp." + nextTemporary++);
         out.add(new Tacky.Unary(op, src, dst));
         return dst;
     }
}
