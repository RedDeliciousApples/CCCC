public sealed interface Ast {
    // ASDL: program = Program(function_definition)
    //         function_definition = Function(identifier name, statement body)
    record Program(FunctionDefinition function) implements Ast {}
    record FunctionDefinition(String name, Statement body) implements Ast {}

    // ASDL: statement = Return(exp)
    sealed interface Statement extends Ast {}
    record Return(Exp exp) implements Statement {}

    // ASDL: exp = Constant(int)
    sealed interface Exp extends Ast {}
    record Constant(int value) implements Exp {}
} 
