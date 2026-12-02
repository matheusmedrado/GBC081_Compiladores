package tam;

/**
 * Uma instrução da listagem: OP(n) d[r]. Os campos que a instrução não usa
 * ficam vazios. Em CALL, n é o registrador do static link (SB, LB, L1...)
 * e, na chamada de primitiva, d é o nome dela (CALL add[PB]).
 */
public final class Instruction {

    public final String op;
    /** O (n) numérico; 0 quando a instrução não mostra o n. */
    public final int n;
    /** O (n) de CALL: o registrador do static link. Null nas outras. */
    public final String link;
    /** O deslocamento, o literal ou o endereço de código. */
    public final int d;
    /** O nome da primitiva em CALL nome[PB]. Null nas outras. */
    public final String primitive;
    /** O registrador-base do d[r]. Null quando não há. */
    public final String register;
    /** O texto original, para o rastro. */
    public final String text;

    Instruction(String op, int n, String link, int d, String primitive, String register, String text) {
        this.op = op;
        this.n = n;
        this.link = link;
        this.d = d;
        this.primitive = primitive;
        this.register = register;
        this.text = text;
    }

    @Override
    public String toString() {
        return text;
    }
}
