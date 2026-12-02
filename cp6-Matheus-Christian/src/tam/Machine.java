package tam;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Interpretador da TAM para as listagens do gerador, no formato dos slides
 * (Aulas 15 a 18): OP(n) d[r], uma instrução por linha, e o que vem depois
 * de ';' é comentário. O laço é o da Aula 15: busca code[CP], avança o CP e
 * executa. Só a pilha é implementada; o heap (new, dispose) e as instruções
 * de destino calculado (JUMPI, CALLI) ficam fora do núcleo do projeto.
 *
 * As palavras e a memória são as da TAM do livro (TAM.Machine das Triangle
 * Tools): add, sub, mult, succ e pred falham com resultado fora de
 * -32767..32767, e a memória de dados tem 1024 palavras. PUSH não
 * inicializa: a palavra fica marcada como sem valor, e o rastro a mostra
 * como ?.
 */
public final class Machine {

    private static final Pattern LINE = Pattern.compile(
            "([A-Z]+)(?:\\(([A-Z0-9]+)\\))?(?:\\s+(-?\\d+|[a-z]+)(?:\\[([A-Z0-9]+)\\])?)?");

    private static final int STACK_SIZE = 1024;
    private static final int MAXINT = 32767;

    private final List<Instruction> code;
    private final int[] memory = new int[STACK_SIZE];
    private final boolean[] defined = new boolean[STACK_SIZE];
    private final String input;
    private int inputPos;
    private final StringBuilder output = new StringBuilder();
    private final StringBuilder trace;
    private final long maxSteps;

    private int cp;
    private int st;
    private int lb;

    private Machine(List<Instruction> code, String input, boolean tracing, long maxSteps) {
        this.code = code;
        this.input = input == null ? "" : input;
        this.trace = tracing ? new StringBuilder() : null;
        this.maxSteps = maxSteps;
    }

    /** O resultado de uma execução: a saída do programa, a pilha final e o rastro. */
    public static final class Result {
        public final String output;
        public final int[] finalStack;
        public final String trace;

        Result(String output, int[] finalStack, String trace) {
            this.output = output;
            this.finalStack = finalStack;
            this.trace = trace;
        }

        public String stackText() {
            return Arrays.toString(finalStack);
        }
    }

    /** Monta a listagem e a executa a partir do endereço 0. */
    public static Result run(String listing, String input, boolean tracing) {
        return run(listing, input, tracing, 10_000_000L);
    }

    public static Result run(String listing, String input, boolean tracing, long maxSteps) {
        Machine machine = new Machine(assemble(listing), input, tracing, maxSteps);
        machine.execute();
        int[] stack = Arrays.copyOf(machine.memory, machine.st);
        return new Result(machine.output.toString(), stack,
                machine.trace == null ? null : machine.trace.toString());
    }

    /** Lê a listagem: uma instrução por linha não vazia, sem o comentário. */
    public static List<Instruction> assemble(String listing) {
        List<Instruction> program = new ArrayList<Instruction>();
        String[] lines = listing.split("\n", -1);
        for (int i = 0; i < lines.length; i++) {
            String text = lines[i];
            int semicolon = text.indexOf(';');
            if (semicolon >= 0) {
                text = text.substring(0, semicolon);
            }
            text = text.trim();
            if (text.isEmpty()) {
                continue;
            }
            Matcher m = LINE.matcher(text);
            if (!m.matches()) {
                throw new TamError("linha " + (i + 1) + " da listagem: instrução inválida '" + text + "'");
            }
            String op = m.group(1);
            String nText = m.group(2);
            String dText = m.group(3);
            String register = m.group(4);
            int n = 0;
            String link = null;
            if (nText != null) {
                if (op.equals("CALL")) {
                    link = nText;
                } else {
                    n = Integer.parseInt(nText);
                }
            }
            int d = 0;
            String primitive = null;
            if (dText != null) {
                if (Character.isLetter(dText.charAt(0))) {
                    primitive = dText;
                } else {
                    d = Integer.parseInt(dText);
                }
            }
            program.add(new Instruction(op, n, link, d, primitive, register, text));
        }
        return program;
    }

    // ---------------------------------------------------------------
    // o laço busca-executa

    private void execute() {
        cp = 0;
        st = 0;
        lb = 0;
        long steps = 0;
        while (true) {
            if (cp < 0 || cp >= code.size()) {
                throw error("CP fora do código: " + cp);
            }
            if (++steps > maxSteps) {
                throw error("mais de " + maxSteps + " instruções executadas (laço infinito?)");
            }
            Instruction instr = code.get(cp);
            if (trace != null) {
                trace.append(String.format("%3d: %-18s %s%n", cp, instr.text, stackText()));
            }
            cp++;
            if (step(instr)) {
                return;
            }
        }
    }

    /** Executa uma instrução. Devolve true no HALT. */
    private boolean step(Instruction i) {
        switch (i.op) {
            case "LOAD":
                load(address(i), i.n);
                return false;
            case "LOADA":
                push(address(i));
                return false;
            case "LOADI":
                load(pop(), i.n);
                return false;
            case "LOADL":
                push(i.d);
                return false;
            case "STORE":
                store(address(i), i.n);
                return false;
            case "STOREI":
                store(pop(), i.n);
                return false;
            case "CALL":
                call(i);
                return false;
            case "RETURN":
                ret(i.n, i.d);
                return false;
            case "PUSH":
                for (int k = 0; k < i.d; k++) {
                    check(st);
                    defined[st] = false;
                    st++;
                }
                return false;
            case "POP":
                pop(i.n, i.d);
                return false;
            case "JUMP":
                cp = address(i);
                return false;
            case "JUMPIF":
                if (pop() == i.n) {
                    cp = address(i);
                }
                return false;
            case "HALT":
                return true;
            default:
                throw error("instrução fora do núcleo: " + i.op);
        }
    }

    private int address(Instruction i) {
        return i.d + register(i.register);
    }

    private int register(String name) {
        if (name == null) {
            throw error("instrução sem registrador-base");
        }
        switch (name) {
            case "CB":
            case "SB":
                return 0;
            case "LB":
                return lb;
            case "ST":
                return st;
            default:
                if (name.matches("L[1-6]")) {
                    int base = lb;
                    for (int k = name.charAt(1) - '0'; k > 0; k--) {
                        base = read(base);
                    }
                    return base;
                }
                throw error("registrador desconhecido: " + name);
        }
    }

    private void call(Instruction i) {
        if ("PB".equals(i.register)) {
            primitive(i.primitive);
            return;
        }
        if (i.link == null) {
            throw error("CALL sem o registrador do static link");
        }
        int staticLink = register(i.link);
        int base = st;
        push(staticLink);
        push(lb);
        push(cp);
        lb = base;
        cp = address(i);
    }

    private void ret(int n, int d) {
        int[] result = popWords(n);
        int returnAddress = read(lb + 2);
        int dynamicLink = read(lb + 1);
        st = lb - d;
        lb = dynamicLink;
        for (int word : result) {
            push(word);
        }
        cp = returnAddress;
    }

    private void pop(int n, int d) {
        int[] kept = popWords(n);
        if (st - d < 0) {
            throw error("POP abaixo da base da pilha");
        }
        st -= d;
        for (int word : kept) {
            push(word);
        }
    }

    // ---------------------------------------------------------------
    // primitivas (Aula 15, slide 13)

    private void primitive(String name) {
        int a;
        int b;
        switch (name) {
            case "id":
                return;
            case "not":
                push(pop() == 0 ? 1 : 0);
                return;
            case "and":
                b = pop();
                a = pop();
                push(a != 0 && b != 0 ? 1 : 0);
                return;
            case "or":
                b = pop();
                a = pop();
                push(a != 0 || b != 0 ? 1 : 0);
                return;
            case "succ":
                push(checked(pop() + 1L));
                return;
            case "pred":
                push(checked(pop() - 1L));
                return;
            case "neg":
                push(-pop());
                return;
            case "add":
                b = pop();
                push(checked((long) pop() + b));
                return;
            case "sub":
                b = pop();
                push(checked((long) pop() - b));
                return;
            case "mult":
                b = pop();
                push(checked((long) pop() * b));
                return;
            case "div":
                b = pop();
                a = pop();
                if (b == 0) {
                    throw error("divisão por zero (div)");
                }
                push(a / b);
                return;
            case "mod":
                b = pop();
                a = pop();
                if (b == 0) {
                    throw error("divisão por zero (mod)");
                }
                push(a % b);
                return;
            case "lt":
                b = pop();
                push(pop() < b ? 1 : 0);
                return;
            case "le":
                b = pop();
                push(pop() <= b ? 1 : 0);
                return;
            case "ge":
                b = pop();
                push(pop() >= b ? 1 : 0);
                return;
            case "gt":
                b = pop();
                push(pop() > b ? 1 : 0);
                return;
            case "eq":
            case "ne": {
                int size = pop();
                int[] right = popWords(size);
                int[] left = popWords(size);
                boolean equal = Arrays.equals(left, right);
                push(equal == name.equals("eq") ? 1 : 0);
                return;
            }
            case "eol":
                push(inputPos >= input.length() || input.charAt(inputPos) == '\n' ? 1 : 0);
                return;
            case "eof":
                push(inputPos >= input.length() ? 1 : 0);
                return;
            case "get":
                write(pop(), inputPos < input.length() ? input.charAt(inputPos++) : -1);
                return;
            case "put":
                output.append((char) pop());
                return;
            case "geteol":
                while (inputPos < input.length() && input.charAt(inputPos) != '\n') {
                    inputPos++;
                }
                if (inputPos < input.length()) {
                    inputPos++;
                }
                return;
            case "puteol":
                output.append('\n');
                return;
            case "getint":
                write(pop(), readInt());
                return;
            case "putint":
                output.append(pop());
                return;
            default:
                throw error("primitiva fora do núcleo: " + name);
        }
    }

    /** O resultado de add, sub, mult, succ e pred, se cabe numa palavra. */
    private int checked(long value) {
        if (value < -MAXINT || value > MAXINT) {
            throw error("estouro: " + value + " não cabe numa palavra (-32767..32767)");
        }
        return (int) value;
    }

    private int readInt() {
        while (inputPos < input.length() && Character.isWhitespace(input.charAt(inputPos))) {
            inputPos++;
        }
        int start = inputPos;
        if (inputPos < input.length() && (input.charAt(inputPos) == '-' || input.charAt(inputPos) == '+')) {
            inputPos++;
        }
        while (inputPos < input.length() && Character.isDigit(input.charAt(inputPos))) {
            inputPos++;
        }
        try {
            return Integer.parseInt(input.substring(start, inputPos));
        } catch (NumberFormatException e) {
            throw error("getint: a entrada não tem um inteiro");
        }
    }

    // ---------------------------------------------------------------
    // memória

    private void push(int value) {
        check(st);
        memory[st] = value;
        defined[st] = true;
        st++;
    }

    private int pop() {
        if (st <= 0) {
            throw error("pilha vazia");
        }
        st--;
        if (!defined[st]) {
            throw error("palavra sem valor no topo da pilha (endereço " + st + ")");
        }
        return memory[st];
    }

    private int[] popWords(int n) {
        int[] words = new int[n];
        for (int k = n - 1; k >= 0; k--) {
            words[k] = pop();
        }
        return words;
    }

    private void load(int addr, int n) {
        for (int k = 0; k < n; k++) {
            push(read(addr + k));
        }
    }

    private void store(int addr, int n) {
        int[] words = popWords(n);
        for (int k = 0; k < n; k++) {
            write(addr + k, words[k]);
        }
    }

    private int read(int addr) {
        if (addr < 0 || addr >= st) {
            throw error("leitura fora da pilha: endereço " + addr);
        }
        if (!defined[addr]) {
            throw error("leitura de palavra sem valor: endereço " + addr);
        }
        return memory[addr];
    }

    private void write(int addr, int value) {
        if (addr < 0 || addr >= st) {
            throw error("escrita fora da pilha: endereço " + addr);
        }
        memory[addr] = value;
        defined[addr] = true;
    }

    private void check(int addr) {
        if (addr >= STACK_SIZE) {
            throw error("memória de dados esgotada (" + STACK_SIZE + " palavras)");
        }
    }

    private String stackText() {
        StringBuilder sb = new StringBuilder("[");
        for (int k = 0; k < st; k++) {
            if (k > 0) {
                sb.append(", ");
            }
            sb.append(defined[k] ? String.valueOf(memory[k]) : "?");
        }
        return sb.append(']').toString();
    }

    private TamError error(String message) {
        return new TamError("erro de execução em CP = " + (cp - 1) + ": " + message
                + ", pilha " + stackText());
    }
}
