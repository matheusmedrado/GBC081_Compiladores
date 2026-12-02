package codegen;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * Guarda as instruções emitidas, uma por endereço, e monta a listagem .tam
 * (Aula 16, slides 17 e 18). Os saltos para frente saem com destino -1 e
 * ficam pendentes no rótulo até o place, que os remenda.
 */
public final class Emitter {

    private static final class Instr {
        String op;
        String n;
        String reg;
        String d;
    }

    /** Instruções que mostram o (n) na listagem. Em CALL, o n é o registrador do static link. */
    private static final Set<String> HAS_N = new HashSet<String>(
            Arrays.asList("LOAD", "LOADI", "STORE", "STOREI", "POP", "JUMPIF", "RETURN"));

    private final List<Instr> code = new ArrayList<Instr>();
    private final List<Label> labels = new ArrayList<Label>();

    /** Emite op(n) d[reg] e devolve o endereço. reg null: sem [r]. */
    public int emit(String op, int n, String reg, int d) {
        Instr i = new Instr();
        i.op = op;
        i.reg = reg;
        i.n = HAS_N.contains(op) ? String.valueOf(n) : null;
        i.d = op.equals("HALT") ? null : String.valueOf(d);
        code.add(i);
        return code.size() - 1;
    }

    /** CALL nome[PB]: chamada de primitiva. */
    public void prim(String name) {
        code.get(emit("CALL", 0, "PB", 0)).d = name;
    }

    /** JUMP ou JUMPIF(n) para o rótulo; fica pendente se ele ainda não tem endereço. */
    public void emitJump(String op, int n, Label target) {
        int a = emit(op, n, "CB", target.addr);
        if (target.addr < 0) {
            target.pending.add(a);
        }
    }

    /** CALL(link) entrada[CB]: chamada de rotina, com o registrador do static link. */
    public void emitCall(String link, Label entry) {
        int a = emit("CALL", 0, "CB", entry.addr);
        code.get(a).n = link;
        if (entry.addr < 0) {
            entry.pending.add(a);
        }
    }

    public Label newLabel() {
        Label l = new Label();
        labels.add(l);
        return l;
    }

    /** O rótulo recebe o endereço da próxima instrução e os saltos pendentes são remendados. */
    public void place(Label l) {
        l.addr = code.size();
        for (int a : l.pending) {
            code.get(a).d = String.valueOf(l.addr);
        }
        l.pending.clear();
    }

    /** Endereço da próxima instrução. */
    public int next() {
        return code.size();
    }

    /** A listagem final; só sai com todos os rótulos postos. */
    public String listing() {
        for (Label l : labels) {
            if (!l.pending.isEmpty()) {
                throw new IllegalStateException("rótulo sem place(): saltos pendentes " + l.pending);
            }
        }
        return dump();
    }

    /** A listagem como está, inclusive com saltos ainda pendentes (-1). */
    public String dump() {
        StringBuilder sb = new StringBuilder();
        for (int a = 0; a < code.size(); a++) {
            Instr i = code.get(a);
            String t = i.op + (i.n == null ? "" : "(" + i.n + ")");
            if (i.d != null) {
                t += " " + i.d + (i.reg == null ? "" : "[" + i.reg + "]");
            }
            sb.append(String.format("%-18s ; %d%n", t, a));
        }
        return sb.toString();
    }
}
