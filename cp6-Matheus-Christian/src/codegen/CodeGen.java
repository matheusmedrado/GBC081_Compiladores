package codegen;

import java.util.IdentityHashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import ast.Assign;
import ast.Bin;
import ast.Block;
import ast.Call;
import ast.CallStmt;
import ast.Decl;
import ast.Expr;
import ast.FuncDecl;
import ast.Id;
import ast.If;
import ast.Literal;
import ast.Param;
import ast.Program;
import ast.Return;
import ast.StmtNode;
import ast.TypeNode;
import ast.Unary;
import ast.Var;
import ast.VarDecl;
import ast.While;
import symbols.Category;
import symbols.Symbol;
import types.Type;
import visitor.Visitor;

/**
 * Gerador de código TAM: um Visitor sobre a AST decorada e conferida pelo
 * CP5, que emite as instruções no Emitter (Aulas 16 a 18). Só recebe
 * programa aceito pela análise; com erro, a geração nem começa.
 *
 * Invariante da pilha: expressão deixa uma palavra; comando deixa a pilha
 * como estava; declaração deixa as palavras que alocou.
 *
 * Layout do programa:
 *   literais string (início da pilha global, decisão 2 do gerador-design.md)
 *   declarações globais, na ordem do texto (função: JUMP por cima do corpo)
 *   CALL(SB) main
 *   HALT
 *   rotinas da biblioteca usadas (putbool, putdouble, putstr, multfixo, divfixo)
 *
 * Como as funções não se aninham, só há dois registros de ativação
 * visíveis: o global (SB) e o da função corrente (LB). Toda função é
 * global, então o static link de toda chamada é SB.
 */
public final class CodeGen implements Visitor<Void> {

    private static final int SCALE = Literals.SCALE;

    private final Emitter e = new Emitter();
    /** Rótulo de entrada de cada função e procedimento do programa. */
    private final Map<Symbol, Label> entries = new IdentityHashMap<Symbol, Label>();
    /** Endereço (d[SB]) de cada literal string. */
    private final Map<String, Integer> strings = new LinkedHashMap<String, Integer>();
    /** Rotinas da biblioteca chamadas pelo programa, na ordem do primeiro uso. */
    private final Map<String, Label> library = new LinkedHashMap<String, Label>();

    /** Próximo deslocamento livre no registro corrente (d[SB] ou d[LB]). */
    private int next = 0;
    /** Palavras de argumento da função corrente: o d do RETURN(n) d. */
    private int args = 0;
    /** Tipo de retorno da função corrente (VOID no procedimento). */
    private Type returnType = Type.VOID;
    /** A declaração de main, achada no percurso das globais. */
    private FuncDecl main;

    private CodeGen() {
    }

    /** Gera a listagem .tam do programa. O programa deve ter sido aceito pela análise. */
    public static String generate(Program program) {
        CodeGen gen = new CodeGen();
        program.accept(gen);
        return gen.e.listing();
    }

    // ---------------------------------------------------------------
    // programa e declarações

    @Override
    public Void visitProgram(Program node) {
        for (String value : StringPool.collect(node)) {
            strings.put(value, next);
            e.emit("LOADL", 0, null, value.length());
            for (int i = 0; i < value.length(); i++) {
                e.emit("LOADL", 0, null, value.charAt(i));
            }
            next += value.length() + 1;
        }
        for (Decl declaration : node.declarations) {
            declaration.accept(this);
        }
        e.emitCall("SB", entries.get(entryPoint()));
        e.emit("HALT", 0, null, 0);
        emitLibrary();
        return null;
    }

    /** O ponto de entrada é o procedimento void main(), sem parâmetros. */
    private Symbol entryPoint() {
        if (main == null) {
            throw new CodeGenError("programa sem o procedimento void main()");
        }
        if (main.returnType != null || !main.parameters.isEmpty()) {
            throw new CodeGenError("linha " + main.line + ": 'main' deve ser void main(), sem parâmetros");
        }
        return main.symbol;
    }

    @Override
    public Void visitVarDecl(VarDecl node) {
        for (Var variable : node.variables) {
            variable.accept(this);
        }
        return null;
    }

    /** Com inicializador, o valor fica no lugar da variável; sem, PUSH 1. */
    @Override
    public Void visitVar(Var node) {
        Symbol symbol = node.symbol;
        symbol.displacement = next;
        if (node.initializer != null) {
            value(node.initializer, symbol.type);
        } else {
            e.emit("PUSH", 0, null, 1);
        }
        next++;
        return null;
    }

    /**
     * JUMP g; entrada: corpo; RETURN(n) d; g: (Aula 18). Os parâmetros ficam
     * abaixo do registro, com deslocamento negativo: com dois, o primeiro em
     * -2[LB] e o segundo em -1[LB]. As locais começam em 3[LB], depois do
     * static link, do dynamic link e do endereço de retorno.
     */
    @Override
    public Void visitFuncDecl(FuncDecl node) {
        Label skip = e.newLabel();
        Label entry = e.newLabel();
        entries.put(node.symbol, entry);
        if (node.name.equals("main")) {
            main = node;
        }
        e.emitJump("JUMP", 0, skip);
        e.place(entry);

        int savedNext = next;
        int savedArgs = args;
        Type savedReturn = returnType;
        args = node.parameters.size();
        for (int i = 0; i < args; i++) {
            node.parameters.get(i).symbol.displacement = i - args;
        }
        next = 3;
        returnType = node.symbol.type;
        // O corpo divide o escopo com os parâmetros: as locais dele somem no RETURN, sem POP.
        for (StmtNode statement : node.body.statements) {
            statement.accept(this);
        }
        e.emit("RETURN", returnType == Type.VOID ? 0 : 1, null, args);
        next = savedNext;
        args = savedArgs;
        returnType = savedReturn;

        e.place(skip);
        return null;
    }

    @Override
    public Void visitParam(Param node) {
        return null;
    }

    @Override
    public Void visitTypeNode(TypeNode node) {
        return null;
    }

    // ---------------------------------------------------------------
    // comandos

    /** As variáveis do bloco saem com POP(0) s no fim dele. */
    @Override
    public Void visitBlock(Block node) {
        int saved = next;
        for (StmtNode statement : node.statements) {
            statement.accept(this);
        }
        int size = next - saved;
        if (size > 0) {
            e.emit("POP", 0, null, size);
        }
        next = saved;
        return null;
    }

    @Override
    public Void visitAssign(Assign node) {
        value(node.value, node.decl.type);
        e.emit("STORE", 1, base(node.decl), node.decl.displacement);
        return null;
    }

    /** Função usada como comando: o resultado sai com POP(0) 1. */
    @Override
    public Void visitCallStmt(CallStmt node) {
        call(node.call);
        if (node.call.decl.category == Category.FUNCTION) {
            e.emit("POP", 0, null, 1);
        }
        return null;
    }

    /** E; JUMPIF(0) g; C1; JUMP h; g: C2; h: (sem else: E; JUMPIF(0) g; C1; g:). */
    @Override
    public Void visitIf(If node) {
        Label g = e.newLabel();
        node.condition.accept(this);
        e.emitJump("JUMPIF", 0, g);
        node.thenBranch.accept(this);
        if (node.elseBranch == null) {
            e.place(g);
            return null;
        }
        Label h = e.newLabel();
        e.emitJump("JUMP", 0, h);
        e.place(g);
        node.elseBranch.accept(this);
        e.place(h);
        return null;
    }

    /** JUMP h; g: C; h: E; JUMPIF(1) g. */
    @Override
    public Void visitWhile(While node) {
        Label g = e.newLabel();
        Label h = e.newLabel();
        e.emitJump("JUMP", 0, h);
        e.place(g);
        node.body.accept(this);
        e.place(h);
        node.condition.accept(this);
        e.emitJump("JUMPIF", 1, g);
        return null;
    }

    /** RETURN(1) d na função, RETURN(0) d no procedimento; d = palavras de argumento. */
    @Override
    public Void visitReturn(Return node) {
        if (node.value != null) {
            value(node.value, returnType);
            e.emit("RETURN", 1, null, args);
        } else {
            e.emit("RETURN", 0, null, args);
        }
        return null;
    }

    // ---------------------------------------------------------------
    // expressões

    @Override
    public Void visitBin(Bin node) {
        String op = node.operator;
        if (op.equals("&&") || op.equals("||")) {
            logic(node);
            return null;
        }
        if (op.equals("==") || op.equals("!=")) {
            Type operands = node.left.type == Type.BOOL ? Type.BOOL : common(node.left.type, node.right.type);
            value(node.left, operands);
            value(node.right, operands);
            e.emit("LOADL", 0, null, 1);
            e.prim(op.equals("==") ? "eq" : "ne");
            return null;
        }
        if (node.type == Type.BOOL) {
            // < <= > >=: os dois lados no tipo comum.
            Type operands = common(node.left.type, node.right.type);
            value(node.left, operands);
            value(node.right, operands);
            e.prim(primitive(op));
            return null;
        }
        // + - * / %. Em ponto fixo, * e / são rotinas da biblioteca: a*b/SCALE e
        // a*SCALE/b direto estourariam a palavra de 16 bits no meio da conta.
        value(node.left, node.type);
        value(node.right, node.type);
        if (node.type == Type.DOUBLE && op.equals("*")) {
            callLibrary("multfixo");
        } else if (node.type == Type.DOUBLE && op.equals("/")) {
            callLibrary("divfixo");
        } else {
            e.prim(primitive(op));
        }
        return null;
    }

    /**
     * Curto-circuito com saltos (Aula 16):
     *   a && b: a; JUMPIF(0) f; b; JUMP h; f: LOADL 0; h:
     *   a || b: a; JUMPIF(1) t; b; JUMP h; t: LOADL 1; h:
     */
    private void logic(Bin node) {
        int shortValue = node.operator.equals("&&") ? 0 : 1;
        Label shortcut = e.newLabel();
        Label end = e.newLabel();
        node.left.accept(this);
        e.emitJump("JUMPIF", shortValue, shortcut);
        node.right.accept(this);
        e.emitJump("JUMP", 0, end);
        e.place(shortcut);
        e.emit("LOADL", 0, null, shortValue);
        e.place(end);
    }

    @Override
    public Void visitUnary(Unary node) {
        value(node.operand, node.type);
        e.prim(node.operator.equals("-") ? "neg" : "not");
        return null;
    }

    @Override
    public Void visitId(Id node) {
        e.emit("LOAD", 1, base(node.decl), node.decl.displacement);
        return null;
    }

    @Override
    public Void visitCall(Call node) {
        call(node);
        return null;
    }

    @Override
    public Void visitLiteral(Literal node) {
        switch (node.kind) {
            case "int":
                e.emit("LOADL", 0, null, Literals.integer(node.value, node.line));
                break;
            case "double":
                e.emit("LOADL", 0, null, Literals.fixed(node.value, node.line));
                break;
            case "char":
                e.emit("LOADL", 0, null, Literals.character(node.value));
                break;
            case "bool":
                e.emit("LOADL", 0, null, node.value.equals("true") ? 1 : 0);
                break;
            case "string":
                // O valor de uma string é o endereço do literal: comprimento e caracteres.
                e.emit("LOADA", 0, "SB", strings.get(Literals.string(node.value)));
                break;
            default:
                throw new CodeGenError("linha " + node.line + ": literal desconhecido " + node.kind);
        }
        return null;
    }

    // ---------------------------------------------------------------
    // chamadas

    /** Argumentos na ordem do texto e depois CALL(SB) entrada (Aula 18). */
    private void call(Call node) {
        Symbol callee = node.decl;
        List<Type> parameters = callee.parameters;
        for (int i = 0; i < node.arguments.size(); i++) {
            value(node.arguments.get(i), parameters.get(i));
        }
        if (callee.isPredefined()) {
            predefined(callee.name);
        } else {
            e.emitCall("SB", entries.get(callee));
        }
    }

    /** O ambiente padrão: primitiva da TAM direto, ou rotina da biblioteca. */
    private void predefined(String name) {
        switch (name) {
            case "putint":
                e.prim("putint");
                break;
            case "putchar":
                e.prim("put");
                break;
            case "puteol":
                e.prim("puteol");
                break;
            case "getint":
                // A palavra do resultado e o endereço dela para getint.
                e.emit("PUSH", 0, null, 1);
                e.emit("LOADA", 0, "ST", -1);
                e.prim("getint");
                break;
            default:
                callLibrary(name);
        }
    }

    /** CALL(SB) para a rotina da biblioteca, que é emitida depois do HALT. */
    private void callLibrary(String name) {
        Label entry = library.get(name);
        if (entry == null) {
            entry = e.newLabel();
            library.put(name, entry);
        }
        e.emitCall("SB", entry);
    }

    // ---------------------------------------------------------------
    // biblioteca (depois do HALT, só as rotinas usadas)

    private void emitLibrary() {
        for (Map.Entry<String, Label> routine : library.entrySet()) {
            e.place(routine.getValue());
            switch (routine.getKey()) {
                case "putbool":
                    putbool();
                    break;
                case "putdouble":
                    putdouble();
                    break;
                case "putstr":
                    putstr();
                    break;
                case "multfixo":
                    multfixo();
                    break;
                case "divfixo":
                    divfixo();
                    break;
                default:
                    throw new IllegalStateException(routine.getKey());
            }
        }
    }

    /** putbool(b): escreve true ou false. */
    private void putbool() {
        Label isFalse = e.newLabel();
        e.emit("LOAD", 1, "LB", -1);
        e.emitJump("JUMPIF", 0, isFalse);
        putText("true");
        e.emit("RETURN", 0, null, 1);
        e.place(isFalse);
        putText("false");
        e.emit("RETURN", 0, null, 1);
    }

    /** putdouble(x): x em ponto fixo; escreve o sinal, a parte inteira, '.' e duas casas. */
    private void putdouble() {
        Label positive = e.newLabel();
        e.emit("LOAD", 1, "LB", -1);
        e.emit("LOADL", 0, null, 0);
        e.prim("lt");
        e.emitJump("JUMPIF", 0, positive);
        e.emit("LOADL", 0, null, '-');
        e.prim("put");
        e.emit("LOAD", 1, "LB", -1);
        e.prim("neg");
        e.emit("STORE", 1, "LB", -1);
        e.place(positive);
        e.emit("LOAD", 1, "LB", -1);
        e.emit("LOADL", 0, null, SCALE);
        e.prim("div");
        e.prim("putint");
        e.emit("LOADL", 0, null, '.');
        e.prim("put");
        e.emit("LOAD", 1, "LB", -1);
        e.emit("LOADL", 0, null, SCALE);
        e.prim("mod");
        e.emit("LOADL", 0, null, 10);
        e.prim("div");
        digit();
        e.emit("LOAD", 1, "LB", -1);
        e.emit("LOADL", 0, null, 10);
        e.prim("mod");
        digit();
        e.emit("RETURN", 0, null, 1);
    }

    /** putstr(s): s é o endereço de [n, c1..cn]; um laço com i em 3[LB]. */
    private void putstr() {
        Label body = e.newLabel();
        Label test = e.newLabel();
        e.emit("LOADL", 0, null, 0);
        e.emitJump("JUMP", 0, test);
        e.place(body);
        e.emit("LOAD", 1, "LB", -1);
        e.emit("LOAD", 1, "LB", 3);
        e.prim("add");
        e.prim("succ");
        e.emit("LOADI", 1, null, 0);
        e.prim("put");
        e.emit("LOAD", 1, "LB", 3);
        e.prim("succ");
        e.emit("STORE", 1, "LB", 3);
        e.place(test);
        e.emit("LOAD", 1, "LB", 3);
        e.emit("LOAD", 1, "LB", -1);
        e.emit("LOADI", 1, null, 0);
        e.prim("lt");
        e.emitJump("JUMPIF", 1, body);
        e.emit("RETURN", 0, null, 1);
    }

    /**
     * multfixo(x, y) = x*y/SCALE, truncado. Com xi = |x|/SCALE, xf = |x|%SCALE
     * e o mesmo para y, |x|*|y|/SCALE = |x|*yi + xi*yf + xf*yf/SCALE: cada
     * parcela é no máximo o resultado, e a conta só estoura quando ele não
     * cabe numa palavra. O sinal fica em 3[LB].
     */
    private void multfixo() {
        signAndAbs();
        e.emit("LOAD", 1, "LB", -2);
        e.emit("LOAD", 1, "LB", -1);
        e.emit("LOADL", 0, null, SCALE);
        e.prim("div");
        e.prim("mult");
        e.emit("LOAD", 1, "LB", -2);
        e.emit("LOADL", 0, null, SCALE);
        e.prim("div");
        e.emit("LOAD", 1, "LB", -1);
        e.emit("LOADL", 0, null, SCALE);
        e.prim("mod");
        e.prim("mult");
        e.prim("add");
        e.emit("LOAD", 1, "LB", -2);
        e.emit("LOADL", 0, null, SCALE);
        e.prim("mod");
        e.emit("LOAD", 1, "LB", -1);
        e.emit("LOADL", 0, null, SCALE);
        e.prim("mod");
        e.prim("mult");
        e.emit("LOADL", 0, null, SCALE);
        e.prim("div");
        e.prim("add");
        applySign();
        e.emit("RETURN", 1, null, 2);
    }

    /**
     * divfixo(x, y) = x*SCALE/y, truncado: (|x|/|y|)*SCALE mais
     * floor(r*SCALE/|y|), com r = |x|%|y|. A segunda parcela sai de SCALE
     * somas de r módulo |y| (o acumulador fica sempre abaixo de |y|), sem
     * calcular r*SCALE, que estouraria. y = 0 falha no div, como no int.
     * Locais: 3 sinal, 4 parte inteira, 5 r, 6 acumulador, 7 parte
     * fracionária, 8 contador.
     */
    private void divfixo() {
        signAndAbs();
        e.emit("LOAD", 1, "LB", -2);
        e.emit("LOAD", 1, "LB", -1);
        e.prim("div");
        e.emit("LOADL", 0, null, SCALE);
        e.prim("mult");
        e.emit("LOAD", 1, "LB", -2);
        e.emit("LOAD", 1, "LB", -1);
        e.prim("mod");
        e.emit("LOADL", 0, null, 0);
        e.emit("LOADL", 0, null, 0);
        e.emit("LOADL", 0, null, SCALE);
        Label body = e.newLabel();
        Label noCarry = e.newLabel();
        Label counted = e.newLabel();
        Label test = e.newLabel();
        e.emitJump("JUMP", 0, test);
        e.place(body);
        // acumulador + r >= |y|, escrito sem a soma: acumulador >= |y| - r.
        e.emit("LOAD", 1, "LB", 6);
        e.emit("LOAD", 1, "LB", -1);
        e.emit("LOAD", 1, "LB", 5);
        e.prim("sub");
        e.prim("ge");
        e.emitJump("JUMPIF", 0, noCarry);
        e.emit("LOAD", 1, "LB", 6);
        e.emit("LOAD", 1, "LB", -1);
        e.emit("LOAD", 1, "LB", 5);
        e.prim("sub");
        e.prim("sub");
        e.emit("STORE", 1, "LB", 6);
        e.emit("LOAD", 1, "LB", 7);
        e.prim("succ");
        e.emit("STORE", 1, "LB", 7);
        e.emitJump("JUMP", 0, counted);
        e.place(noCarry);
        e.emit("LOAD", 1, "LB", 6);
        e.emit("LOAD", 1, "LB", 5);
        e.prim("add");
        e.emit("STORE", 1, "LB", 6);
        e.place(counted);
        e.emit("LOAD", 1, "LB", 8);
        e.prim("pred");
        e.emit("STORE", 1, "LB", 8);
        e.place(test);
        e.emit("LOAD", 1, "LB", 8);
        e.emit("LOADL", 0, null, 0);
        e.prim("gt");
        e.emitJump("JUMPIF", 1, body);
        e.emit("LOAD", 1, "LB", 4);
        e.emit("LOAD", 1, "LB", 7);
        e.prim("add");
        applySign();
        e.emit("RETURN", 1, null, 2);
    }

    /** Em 3[LB], se o resultado é negativo (x < 0 diferente de y < 0); x e y viram |x| e |y|. */
    private void signAndAbs() {
        e.emit("LOAD", 1, "LB", -2);
        e.emit("LOADL", 0, null, 0);
        e.prim("lt");
        e.emit("LOAD", 1, "LB", -1);
        e.emit("LOADL", 0, null, 0);
        e.prim("lt");
        e.emit("LOADL", 0, null, 1);
        e.prim("ne");
        for (int d = -2; d <= -1; d++) {
            Label positive = e.newLabel();
            e.emit("LOAD", 1, "LB", d);
            e.emit("LOADL", 0, null, 0);
            e.prim("lt");
            e.emitJump("JUMPIF", 0, positive);
            e.emit("LOAD", 1, "LB", d);
            e.prim("neg");
            e.emit("STORE", 1, "LB", d);
            e.place(positive);
        }
    }

    /** Troca o sinal do valor no topo se 3[LB] diz que o resultado é negativo. */
    private void applySign() {
        Label done = e.newLabel();
        e.emit("LOAD", 1, "LB", 3);
        e.emitJump("JUMPIF", 0, done);
        e.prim("neg");
        e.place(done);
    }

    private void putText(String text) {
        for (int i = 0; i < text.length(); i++) {
            e.emit("LOADL", 0, null, text.charAt(i));
            e.prim("put");
        }
    }

    /** O dígito no topo vira o caractere e é escrito. */
    private void digit() {
        e.emit("LOADL", 0, null, '0');
        e.prim("add");
        e.prim("put");
    }

    // ---------------------------------------------------------------
    // auxiliares

    /** Gera a expressão e converte o valor para o tipo esperado. */
    private void value(Expr expr, Type expected) {
        expr.accept(this);
        if (expected == Type.DOUBLE && expr.type != Type.DOUBLE) {
            // char e int → double: o inteiro vira ponto fixo.
            e.emit("LOADL", 0, null, SCALE);
            e.prim("mult");
        }
    }

    /** Tipo comum de dois numéricos: double se um deles for double, senão int. */
    private static Type common(Type a, Type b) {
        return a == Type.DOUBLE || b == Type.DOUBLE ? Type.DOUBLE : Type.INT;
    }

    /** Globais em d[SB]; locais e parâmetros da função corrente em d[LB]. */
    private static String base(Symbol symbol) {
        return symbol.level == 0 ? "SB" : "LB";
    }

    private static String primitive(String op) {
        switch (op) {
            case "+": return "add";
            case "-": return "sub";
            case "*": return "mult";
            case "/": return "div";
            case "%": return "mod";
            case "<": return "lt";
            case "<=": return "le";
            case ">": return "gt";
            case ">=": return "ge";
            default: throw new IllegalStateException("operador " + op);
        }
    }
}
