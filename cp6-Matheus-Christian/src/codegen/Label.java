package codegen;

import java.util.ArrayList;
import java.util.List;

/** Um endereço de código ainda não conhecido (Aula 16, backpatching). */
public final class Label {

    /** -1 até o place. */
    int addr = -1;
    /** Endereços dos saltos emitidos antes do place, à espera do remendo. */
    final List<Integer> pending = new ArrayList<Integer>();
}
