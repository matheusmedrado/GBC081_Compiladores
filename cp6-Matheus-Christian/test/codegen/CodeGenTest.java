package codegen;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.DataInputStream;
import java.io.IOException;
import java.io.PrintStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

import compiler.Compiler;
import tam.Machine;
import tam.ObjectCode;
import tam.TamError;

/**
 * Testes do CP6. Três partes:
 *   o Emitter, o interpretador e o código objeto sozinhos, com os exemplos
 *   dos slides, e as rotinas de ponto fixo;
 *   cada test/geracao/X.txt compilado e executado, com a saída e a pilha
 *   final comparadas com test/esperado-geracao/X.saida e, quando existe,
 *   a listagem comparada com X.tam;
 *   os programas da apresentação, com a saída de java compiler.Main --pilha
 *   comparada com apresentacao/esperado/.
 * As saídas e as listagens esperadas foram escritas à mão, antes de rodar.
 */
public class CodeGenTest {

    private static int passed = 0;
    private static final List<String> failed = new ArrayList<String>();

    interface Check {
        String run() throws Exception;
    }

    public static void main(String[] args) {
        System.out.println("== Emitter (Aula 16) ==");
        run("backpatching do if: JUMPIF(0) 3 remendado para 7", CodeGenTest::backpatch);
        run("salto para trás sai pronto, sem pendência", CodeGenTest::backwardJump);
        run("listing() recusa rótulo sem place", CodeGenTest::missingPlace);
        run("formato da listagem: OP(n) d[r] ; endereço", CodeGenTest::listingFormat);

        System.out.println();
        System.out.println("== interpretador TAM (Aula 15) ==");
        run("sub calcula primeiro menos segundo", () -> stack("LOADL 9\nLOADL 4\nCALL sub[PB]\nHALT", "[5]"));
        run("div e mod truncam como no Java", () -> stack(
                "LOADL -7\nLOADL 2\nCALL div[PB]\nLOADL -7\nLOADL 2\nCALL mod[PB]\nHALT", "[-3, -1]"));
        run("POP(1) 2 sobre 1 2 3 4 deixa 1 4", () -> stack(
                "LOADL 1\nLOADL 2\nLOADL 3\nLOADL 4\nPOP(1) 2\nHALT", "[1, 4]"));
        run("eq usa o LOADL n do tamanho", () -> stack("LOADL 7\nLOADL 7\nLOADL 1\nCALL eq[PB]\nHALT", "[1]"));
        run("LOADA e getint: lê 41 e imprime 42", CodeGenTest::getint);
        run("CALL e RETURN(1) 2: cabeçalho de 3 palavras e argumentos removidos", CodeGenTest::callReturn);
        run("ler palavra sem valor é erro de execução", CodeGenTest::undefinedWord);
        run("divisão por zero é erro de execução", CodeGenTest::divisionByZero);
        run("add fora de -32767..32767 é estouro, como na TAM do livro", () -> expectError(
                "LOADL 32767\nLOADL 1\nCALL add[PB]\nHALT", "estouro"));
        run("memória de dados de 1024 palavras", () -> expectError("PUSH 1025\nHALT", "memória de dados esgotada"));

        System.out.println();
        System.out.println("== código objeto da TAM do livro (Triangle Tools 2.1) ==");
        run("op, r, n, d de cada instrução, com os números de TAM.Machine", CodeGenTest::objectCode);

        System.out.println();
        System.out.println("== double em ponto fixo numa palavra de 16 bits ==");
        run("2.5 * 4.0 e -1.25 * 1.25 sem estourar no meio", () -> output(
                "putdouble(2.5 * 4.0); puteol(); putdouble(-1.25 * 1.25); puteol();", "10.00\n-1.56\n"));
        run("150.0 * 2.0 e 0.01 * 0.5", () -> output(
                "putdouble(150.0 * 2.0); puteol(); putdouble(0.01 * 0.5); puteol();", "300.00\n0.00\n"));
        run("100.0 / 3.0, 1 / -3.0 e 327.67 / 327.67", () -> output(
                "putdouble(100.0 / 3.0); puteol(); putdouble(1 / -3.0); puteol(); putdouble(327.67 / 327.67); puteol();",
                "33.33\n-0.33\n1.00\n"));
        run("resultado fora da faixa é estouro", () -> runtimeError("putdouble(200.0 * 2.0);", "estouro"));
        run("divisão de double por zero é erro de execução", () -> runtimeError(
                "double z = 0; putdouble(1.0 / z);", "divisão por zero"));
        run("literal int acima de 32767 é recusado pelo gerador", () -> generationError(
                "putint(32768);", "literal 32768 não cabe numa palavra da TAM"));
        run("literal double acima de 327.67 é recusado pelo gerador", () -> generationError(
                "putdouble(327.68);", "literal 327.68 não cabe numa palavra da TAM"));

        System.out.println();
        System.out.println("== programas: listagem, saída e pilha final ==");
        program("argumentos assimétricos (dif)", "g01_dif");
        program("recursão (fat)", "g02_fat");
        program("procedimento: RETURN(0) 1 e return no meio", "g03_procedimento");
        program("função como comando: POP(0) 1", "g04_funcao_comando");
        program("while com o teste no fim", "g05_while");
        program("if, else if e else", "g06_if_else");
        program("&& e || em curto-circuito", "g07_curto_circuito");
        program("blocos aninhados e POP(0) s", "g08_blocos");
        program("double em ponto fixo", "g09_double");
        program("string: literais e endereços", "g10_string");
        program("char e int", "g11_char_int");
        program("entrada com getint", "g12_entrada");
        program("globais com inicializador que chama função", "g13_globais");
        program("return de dentro do laço e do bloco", "g14_return_laco");
        run("sem void main(): aceito, mas sem listagem", CodeGenTest::withoutMain);

        System.out.println();
        System.out.println("== programas da apresentação ==");
        presentation("1. erro léxico", "1-erro-lexico");
        presentation("2. erro sintático", "2-erro-sintatico");
        presentation("3. erro semântico (declaração e tipo)", "3-erro-semantico");
        presentation("4. variáveis e main", "4-variaveis-main");
        presentation("5. função simples e main", "5-funcao-main");
        run("5. listagem igual à escrita à mão", () -> same(
                read("apresentacao/esperado/5-funcao-main.tam"),
                Compiler.compile(read("apresentacao/5-funcao-main.txt")).listing));
        run("programas com erro não chegam ao gerador", CodeGenTest::errorsStop);

        System.out.println();
        System.out.println(passed + failed.size() + " testes, " + passed + " passaram, "
                + failed.size() + " falharam");
        for (String name : failed) {
            System.out.println("  falhou: " + name);
        }
        if (!failed.isEmpty()) {
            System.exit(1);
        }
    }

    // ---------------------------------------------------------------
    // Emitter

    private static String backpatch() {
        Emitter e = new Emitter();
        Label g = e.newLabel();
        Label h = e.newLabel();
        e.emit("LOAD", 1, "SB", 0);
        e.emit("LOADL", 0, null, 0);
        e.prim("gt");
        e.emitJump("JUMPIF", 0, g);
        e.emit("LOADL", 0, null, 1);
        e.emit("STORE", 1, "SB", 1);
        e.emitJump("JUMP", 0, h);
        if (!e.dump().contains(String.format("%-18s ; 3", "JUMPIF(0) -1[CB]"))) {
            return "antes do place o salto deveria estar com -1:\n" + e.dump();
        }
        e.place(g);
        e.emit("LOADL", 0, null, 2);
        e.emit("STORE", 1, "SB", 1);
        e.place(h);
        String listing = e.listing();
        if (!listing.contains(String.format("%-18s ; 3", "JUMPIF(0) 7[CB]"))
                || !listing.contains(String.format("%-18s ; 6", "JUMP 9[CB]"))) {
            return "saltos não remendados:\n" + listing;
        }
        return null;
    }

    private static String backwardJump() {
        Emitter e = new Emitter();
        Label top = e.newLabel();
        e.place(top);
        e.emit("LOADL", 0, null, 1);
        e.emitJump("JUMPIF", 1, top);
        return top.pending.isEmpty() && e.listing().contains("JUMPIF(1) 0[CB]") ? null : e.dump();
    }

    private static String missingPlace() {
        Emitter e = new Emitter();
        e.emitJump("JUMP", 0, e.newLabel());
        try {
            e.listing();
            return "listing() deveria lançar IllegalStateException";
        } catch (IllegalStateException expected) {
            return null;
        }
    }

    private static String listingFormat() {
        Emitter e = new Emitter();
        e.emit("LOAD", 1, "LB", -1);
        e.emit("LOADL", 0, null, 3);
        e.prim("add");
        e.emit("PUSH", 0, null, 1);
        e.emit("POP", 0, null, 2);
        e.emit("RETURN", 1, null, 2);
        Label f = e.newLabel();
        e.place(f);
        e.emitCall("SB", f);
        e.emit("HALT", 0, null, 0);
        String expected = String.format("%-18s ; 0%n%-18s ; 1%n%-18s ; 2%n%-18s ; 3%n%-18s ; 4%n%-18s ; 5%n%-18s ; 6%n%-18s ; 7%n",
                "LOAD(1) -1[LB]", "LOADL 3", "CALL add[PB]", "PUSH 1", "POP(0) 2", "RETURN(1) 2",
                "CALL(SB) 6[CB]", "HALT");
        return same(expected, e.listing());
    }

    // ---------------------------------------------------------------
    // interpretador

    private static String stack(String listing, String expected) {
        String actual = Machine.run(listing, "", false).stackText();
        return actual.equals(expected) ? null : "pilha " + actual + ", esperado " + expected;
    }

    private static String getint() {
        Machine.Result r = Machine.run(
                "PUSH 1\nLOADA 0[SB]\nCALL getint[PB]\nLOAD(1) 0[SB]\nLOADL 1\nCALL add[PB]\nCALL putint[PB]\nPOP(0) 1\nHALT",
                "41\n", false);
        return r.output.equals("42") && r.stackText().equals("[]") ? null : r.output + " " + r.stackText();
    }

    private static String callReturn() {
        // dif(7, 2): a em -2[LB], b em -1[LB].
        String listing = "JUMP 5[CB]\nLOAD(1) -2[LB]\nLOAD(1) -1[LB]\nCALL sub[PB]\nRETURN(1) 2\n"
                + "LOADL 7\nLOADL 2\nCALL(SB) 1[CB]\nHALT";
        Machine.Result r = Machine.run(listing, "", true);
        if (!r.stackText().equals("[5]")) {
            return "pilha " + r.stackText();
        }
        return r.trace.contains("  4: RETURN(1) 2        [7, 2, 0, 0, 8, 5]") ? null : "rastro:\n" + r.trace;
    }

    private static String undefinedWord() {
        return expectError("PUSH 1\nLOAD(1) 0[SB]\nHALT", "palavra sem valor");
    }

    private static String divisionByZero() {
        return expectError("LOADL 1\nLOADL 0\nCALL div[PB]\nHALT", "divisão por zero");
    }

    private static String objectCode() throws IOException {
        String listing = "LOAD(1) -1[LB]\nLOADL 7\nCALL add[PB]\nCALL(SB) 5[CB]\nJUMPIF(0) 2[CB]\n"
                + "RETURN(1) 2\nPOP(0) 1\nLOADA 3[SB]\nHALT";
        int[][] expected = {
            {0, 8, 1, -1}, {3, 0, 0, 7}, {6, 2, 4, 8}, {6, 0, 4, 5}, {14, 0, 0, 2},
            {8, 0, 1, 2}, {11, 0, 0, 1}, {1, 4, 0, 3}, {15, 0, 0, 0}};
        DataInputStream in = new DataInputStream(new ByteArrayInputStream(ObjectCode.assemble(listing)));
        for (int[] instruction : expected) {
            int[] actual = {in.readInt(), in.readInt(), in.readInt(), in.readInt()};
            if (!Arrays.equals(instruction, actual)) {
                return "esperado " + Arrays.toString(instruction) + ", veio " + Arrays.toString(actual);
            }
        }
        return in.available() == 0 ? null : "sobraram " + in.available() + " bytes";
    }

    /** Um main com os comandos dados, compilado e executado. */
    private static Machine.Result execute(String body) {
        Compiler.Result result = Compiler.compile("void main() { " + body + " }");
        if (!result.compiled()) {
            throw new IllegalStateException("não compilou:\n" + result.report);
        }
        return Machine.run(result.listing, "", false);
    }

    private static String output(String body, String expected) {
        return same(expected, execute(body).output);
    }

    private static String runtimeError(String body, String fragment) {
        try {
            execute(body);
            return "deveria dar erro de execução";
        } catch (TamError e) {
            return e.getMessage().contains(fragment) ? null : e.getMessage();
        }
    }

    private static String generationError(String body, String fragment) {
        Compiler.Result result = Compiler.compile("void main() { " + body + " }");
        if (result.compiled()) {
            return "deveria ser recusado pelo gerador";
        }
        return result.report.contains(fragment) ? null : result.report;
    }

    private static String expectError(String listing, String fragment) {
        try {
            Machine.run(listing, "", false);
            return "deveria dar erro de execução";
        } catch (TamError e) {
            return e.getMessage().contains(fragment) ? null : e.getMessage();
        }
    }

    // ---------------------------------------------------------------
    // programas

    private static void program(String name, String file) {
        run(name, () -> {
            Compiler.Result result = Compiler.compile(read("test/geracao/" + file + ".txt"));
            if (!result.compiled()) {
                return "não compilou:\n" + result.report;
            }
            Path tam = Paths.get("test/esperado-geracao/" + file + ".tam");
            if (Files.exists(tam)) {
                String diff = same(read(tam.toString()), result.listing);
                if (diff != null) {
                    return "listagem:\n" + diff;
                }
            }
            Path in = Paths.get("test/geracao/" + file + ".entrada");
            String input = Files.exists(in) ? read(in.toString()) : "";
            Machine.Result run = Machine.run(result.listing, input, false);
            String actual = run.output + "pilha final: " + run.stackText() + "\n";
            return same(read("test/esperado-geracao/" + file + ".saida"), actual);
        });
    }

    private static String withoutMain() throws IOException {
        Compiler.Result result = Compiler.compile(read("test/geracao/g15_sem_main.txt"));
        if (result.compiled()) {
            return "não deveria gerar listagem";
        }
        return same(read("test/esperado-geracao/g15_sem_main.saida"), result.report);
    }

    private static void presentation(String name, String file) {
        run(name, () -> {
            ByteArrayOutputStream bytes = new ByteArrayOutputStream();
            PrintStream out = new PrintStream(bytes, true, "UTF-8");
            String source = "apresentacao/" + file + ".txt";
            compiler.Main.run(new String[] {"--pilha", source}, "", out, out);
            StringBuilder actual = new StringBuilder();
            for (String line : bytes.toString("UTF-8").split("\n", -1)) {
                if (!line.startsWith("código gerado: ")) {
                    actual.append(line).append('\n');
                }
            }
            actual.setLength(actual.length() - 1);
            return same(read("apresentacao/esperado/" + file + ".txt"), actual.toString());
        });
    }

    private static String errorsStop() throws IOException {
        for (String file : new String[] {"1-erro-lexico", "2-erro-sintatico", "3-erro-semantico"}) {
            Compiler.Result result = Compiler.compile(read("apresentacao/" + file + ".txt"));
            if (result.compiled() || !result.report.endsWith("programa rejeitado\n")) {
                return file + " chegou ao gerador";
            }
        }
        return null;
    }

    // ---------------------------------------------------------------
    // auxiliares

    private static String read(String path) throws IOException {
        return new String(Files.readAllBytes(Paths.get(path)), StandardCharsets.UTF_8).replace("\r\n", "\n");
    }

    private static String same(String expected, String actual) {
        if (expected.equals(actual)) {
            return null;
        }
        String[] e = expected.split("\n", -1);
        String[] a = actual.split("\n", -1);
        for (int i = 0; i < Math.max(e.length, a.length); i++) {
            String el = i < e.length ? e[i] : "(fim)";
            String al = i < a.length ? a[i] : "(fim)";
            if (!el.equals(al)) {
                return "linha " + (i + 1) + ": esperado '" + el + "', veio '" + al + "'";
            }
        }
        return "diferença só no fim de linha";
    }

    private static void run(String name, Check check) {
        String problem;
        try {
            problem = check.run();
        } catch (Exception | Error e) {
            problem = "exceção: " + e;
        }
        if (problem == null) {
            passed++;
            System.out.println("  ok      " + name);
        } else {
            failed.add(name);
            System.out.println("  FALHOU  " + name + "\n          " + problem.replace("\n", "\n          "));
        }
    }
}
