package tam;

import java.io.ByteArrayOutputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.util.Arrays;
import java.util.List;

/**
 * Converte a listagem no código objeto da TAM do livro (Watt e Brown,
 * Triangle Tools 2.1): cada instrução são quatro int (op, r, n, d), na
 * ordem de TAM.Instruction.write. O arquivo roda no interpretador
 * fornecido pelo professor: java -cp Triangle-2.1.jar TAM.Interpreter x.obj
 */
public final class ObjectCode {

    /** Os códigos de operação de TAM.Machine, na ordem do opcode (9 não é usado). */
    private static final List<String> OPCODES = Arrays.asList(
            "LOAD", "LOADA", "LOADI", "LOADL", "STORE", "STOREI", "CALL", "CALLI",
            "RETURN", null, "PUSH", "POP", "JUMP", "JUMPI", "JUMPIF", "HALT");

    /** Os números de registrador de TAM.Machine. */
    private static final List<String> REGISTERS = Arrays.asList(
            "CB", "CT", "PB", "PT", "SB", "ST", "HB", "HT",
            "LB", "L1", "L2", "L3", "L4", "L5", "L6", "CP");

    /** As primitivas, pelo deslocamento a partir de PB (id é 1). */
    private static final List<String> PRIMITIVES = Arrays.asList(
            null, "id", "not", "and", "or", "succ", "pred", "neg", "add", "sub",
            "mult", "div", "mod", "lt", "le", "ge", "gt", "eq", "ne", "eol",
            "eof", "get", "put", "geteol", "puteol", "getint", "putint", "new", "dispose");

    private ObjectCode() {
    }

    /** O código objeto da listagem. */
    public static byte[] assemble(String listing) {
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        DataOutputStream out = new DataOutputStream(bytes);
        try {
            for (Instruction i : Machine.assemble(listing)) {
                int[] word = encode(i);
                for (int field : word) {
                    out.writeInt(field);
                }
            }
            out.flush();
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
        return bytes.toByteArray();
    }

    /** {op, r, n, d}. Na chamada de primitiva, r = PB, d = o deslocamento dela e n = SB, como no compilador Triangle. */
    static int[] encode(Instruction i) {
        int op = number(OPCODES, i.op, "instrução");
        int r = i.register == null ? 0 : number(REGISTERS, i.register, "registrador");
        int n = i.n;
        int d = i.d;
        if (i.op.equals("CALL")) {
            n = number(REGISTERS, i.link == null ? "SB" : i.link, "registrador");
            if (i.primitive != null) {
                d = number(PRIMITIVES, i.primitive, "primitiva");
            }
        }
        return new int[] {op, r, n, d};
    }

    private static int number(List<String> names, String name, String what) {
        int k = names.indexOf(name);
        if (k < 0) {
            throw new TamError(what + " desconhecido no código objeto: " + name);
        }
        return k;
    }
}
