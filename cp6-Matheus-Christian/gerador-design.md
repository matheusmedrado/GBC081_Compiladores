# Gerador de código e decisões

Construção de Compiladores (GBC081), Checkpoint 6. Grupo Matheus-Christian.

O gerador (`src/codegen/CodeGen.java`) é um `Visitor<Void>` que percorre a AST decorada pelo CP4 e conferida pelo CP5 e emite instruções TAM no `Emitter`, nos esquemas das Aulas 16 a 18. Só roda com `Analysis.accepted()`: programa com erro léxico, sintático, de identificação ou de tipo não chega aqui. As listagens e saídas esperadas em `test/esperado-geracao/` e `apresentacao/esperado/` foram escritas à mão a partir destes esquemas, antes de rodar.

## 1. Esquemas de código

Invariante da pilha (Aula 16): expressão deixa uma palavra; comando deixa a pilha como estava; declaração deixa as palavras que alocou.

| Construção | Código |
|---|---|
| literal | `LOADL v` (string: `LOADA d[SB]`, ver seção 2) |
| `x` | `LOAD(1) d[SB]` (global) ou `LOAD(1) d[LB]` (local, parâmetro) |
| `a op b` | `a; b; CALL op[PB]` com `+ - * / % < <= > >=` → `add sub mult div mod lt le gt ge` (`*` e `/` de `double`: `a; b; CALL(SB) multfixo` ou `divfixo`, seção 2) |
| `a == b`, `a != b` | `a; b; LOADL 1; CALL eq[PB]` (ou `ne`) |
| `a && b` | `a; JUMPIF(0) f; b; JUMP h; f: LOADL 0; h:` |
| `a \|\| b` | `a; JUMPIF(1) t; b; JUMP h; t: LOADL 1; h:` |
| `-a`, `!a` | `a; CALL neg[PB]`, `a; CALL not[PB]` |
| `T x = e;` / `T x;` | `e` (o valor fica no lugar de `x`) / `PUSH 1` |
| `x = e;` | `e; STORE(1) d[r]` |
| `{ ... }` | os comandos; `POP(0) s` no fim, com `s` palavras declaradas no bloco |
| `if (E) C1 else C2` | `E; JUMPIF(0) g; C1; JUMP h; g: C2; h:` (sem `else`: `E; JUMPIF(0) g; C1; g:`) |
| `while (E) C` | `JUMP h; g: C; h: E; JUMPIF(1) g` |
| declaração de `f` | `JUMP g; f: corpo; RETURN(n) d; g:` |
| `f(a1..an)` | `a1; ...; an; CALL(SB) f[CB]` |
| `f(...);` com `f` função | a chamada e `POP(0) 1` |
| `return e;` / `return;` | `e; RETURN(1) d` / `RETURN(0) d` |

Os saltos para frente usam backpatching (Aula 16): `emitJump` emite com destino -1 e anota o salto no `Label`; `place` dá o endereço e remenda. `listing()` recusa rótulo sem `place`. O `Emitter` é o dos slides, com `emitCall`, que põe o registrador do static link no `(n)` do `CALL`.

No `RETURN(n) d`, `n` é 1 na função e 0 no procedimento, e `d` é o número de parâmetros (cada um ocupa uma palavra). O `RETURN` do fim do corpo sai sempre, como no `fat` da Aula 18: no procedimento é o retorno normal; na função não é executado, porque a decisão 9 do CP5 garante `return` em todos os caminhos.

## 2. Representação dos tipos

| Tipo | Palavras | Representação |
|---|---|---|
| `int` | 1 | o inteiro, de -32767 a 32767 (a palavra de 16 bits da TAM do livro) |
| `bool` | 1 | 0 é `false`, 1 é `true` |
| `char` | 1 | o código do caractere; `char → int` não gera instrução |
| `double` | 1 | ponto fixo com fator 100: 2.5 é a palavra 250 |
| `string` | 1 | o endereço do literal, uma área com o comprimento e um caractere por palavra |

**double (revisa o plano do CP5).** O CP5 previa duas palavras e rotinas de biblioteca para cada operação. Escolhemos a opção de uma palavra em ponto fixo, uma das alternativas da Aula 16, porque assim `+`, `-`, `neg` e as comparações são as próprias primitivas inteiras, `eq` usa `LOADL 1` como os outros tipos e todo valor tem uma palavra, o que mantém `RETURN(1)`, `POP(0) 1` e os deslocamentos iguais para todos os tipos. Só três pontos mudam:

- `int`/`char → double` (inicializador, atribuição, argumento, `return` e operando misturado): `LOADL 100; CALL mult[PB]`;
- `a * b`: `a; b; CALL(SB) multfixo`, rotina da biblioteca que devolve `a·b/100`;
- `a / b`: `a; b; CALL(SB) divfixo`, rotina da biblioteca que devolve `a·100/b`.

O esquema direto da Aula 16 (`mult` e depois `LOADL 100; CALL div`, ou `LOADL 100; CALL mult` antes do `div`) estoura a palavra de 16 bits no meio da conta: `1.25 * 3.0` calcula `125 · 300 = 37500`, o caso que o slide avisa. As duas rotinas evitam o produto intermediário. `multfixo` separa `|x| = 100·xi + xf` e `|y| = 100·yi + yf` e soma `|x|·yi + xi·yf + xf·yf/100`; cada parcela é no máximo o resultado. `divfixo` soma `(|x|/|y|)·100` e `floor(r·100/|y|)`, com `r = |x| % |y|`; a segunda parcela sai de 100 somas de `r` módulo `|y|`, sem nunca calcular `r·100`. Nas duas, o sinal é o de `x < 0` diferente de `y < 0`, e a divisão por zero falha no `div`, como no `int`.

O preço: duas casas decimais (o literal é arredondado na segunda casa, metade para cima, e o `*` e o `/` truncam em direção a zero, como o `div`) e a faixa da palavra: `-327.67..327.67`. Literal fora da faixa é recusado pelo gerador; conta cujo resultado sai da faixa falha com estouro, nos dois interpretadores.

**string (revisa o plano do CP5).** O CP5 previa o heap. Como a linguagem não tem operador sobre `string` (decisão 4), toda string do programa é um literal, e literais não mudam. Por isso o gerador junta os literais distintos (`StringPool`, uma pré-passada) e os põe no início da pilha global, antes das variáveis globais: `LOADL n` e um `LOADL c` por caractere. O valor de uma string é o endereço da área (`LOADA d[SB]`); atribuir, passar e devolver copiam só esse endereço, como o CP5 previa. Sem heap, `new` e `dispose` não são usados.

## 3. Entrada e saída: o ambiente padrão

A linguagem não tem comando de E/S (seção 8 de `tipos-design.md`). Em vez de mudar a gramática, a identificação declara no escopo global, antes do programa, um ambiente padrão de nomes predefinidos (`symbols/StandardEnvironment.java`), como o ambiente padrão do Triangle. Eles passam pelas mesmas regras de chamada do CP5 (aridade, compatibilidade dos argumentos, procedimento não é valor) e não podem ser redeclarados no escopo global.

| Nome | Assinatura | Código |
|---|---|---|
| `putint` | `void putint(int)` | `CALL putint[PB]` |
| `putchar` | `void putchar(char)` | `CALL put[PB]` |
| `puteol` | `void puteol()` | `CALL puteol[PB]` |
| `getint` | `int getint()` | `PUSH 1; LOADA -1[ST]; CALL getint[PB]` (a palavra do resultado e o endereço dela) |
| `putbool` | `void putbool(bool)` | rotina da biblioteca: escreve `true` ou `false` |
| `putdouble` | `void putdouble(double)` | rotina da biblioteca: sinal, parte inteira, `.` e duas casas |
| `putstr` | `void putstr(string)` | rotina da biblioteca: um laço com `LOADI` sobre os caracteres |

As rotinas da biblioteca são geradas em TAM depois do `HALT`, só as que o programa usa, e chamadas com `CALL(SB)` como qualquer função global. As mesmas regras valem para `multfixo` e `divfixo` (seção 2), que não têm nome na linguagem.

## 4. Variáveis, níveis e registros de ativação

As funções não se aninham (a gramática não deixa), então só dois registros de ativação são visíveis em cada ponto: o global e o da função corrente. A regra `k = nível corrente − nível do símbolo` da Aula 17 fica com dois casos:

- símbolo de nível 0 (global): `d[SB]`;
- qualquer outro (parâmetro ou local da função, em qualquer bloco): `d[LB]`.

O `Symbol` do CP4 guarda o nível e, agora, o deslocamento (`displacement`), gravado pelo gerador; a identificação passou a gravar em cada declaração (`Var`, `Param`, `FuncDecl`) o seu símbolo. Na função com `n` parâmetros, o parâmetro `i` (a partir de 0) fica em `(i − n)[LB]`; as locais começam em `3[LB]`, depois do static link, do dynamic link e do endereço de retorno. Os blocos internos continuam o mesmo registro: o deslocamento livre (`next`) é salvo antes do bloco e restaurado depois do `POP`. O corpo da função não emite `POP`: o `RETURN` desfaz o registro inteiro, inclusive de dentro de laços e blocos.

Toda função é global, então o static link de toda chamada é `SB` (`CALL(SB)`), inclusive na recursão.

## 5. O programa

1. Os literais `string` (seção 2).
2. As declarações globais, na ordem do texto. Variáveis deixam o valor na pilha; funções saltam o próprio corpo. Um inicializador global pode chamar uma função declarada antes dele.
3. `CALL(SB) main[CB]` e `HALT`.
4. As rotinas da biblioteca usadas.

O ponto de entrada é o procedimento `void main()`, sem parâmetros. Sem ele, o programa passa pela análise, mas o gerador acusa `programa sem o procedimento void main()` e não produz listagem. Como as globais não são desempilhadas, a pilha final depois do `HALT` tem os literais e as variáveis globais, e nada mais (Aula 18: "confira o estado final da pilha").

## 6. O interpretador

`src/tam/Machine.java` executa a listagem no formato dos slides (`OP(n) d[r]`, comentário depois de `;`), com o laço busca-executa da Aula 15, as instruções do núcleo e as primitivas aritméticas, lógicas e de E/S. `--trace` mostra, antes de cada instrução, o endereço, a instrução e a pilha (palavra sem valor aparece como `?`). Diferente do interpretador de verificação dos slides, que preenche o `PUSH` com zero, o nosso trata a leitura de palavra sem valor como erro de execução: um programa que lê variável sem valor (o aviso do CP5) para com mensagem, em vez de usar um zero por acaso. Também são erros de execução a divisão por zero, sair da pilha e passar de 10 milhões de instruções. As palavras e a memória são as da TAM do livro: `add`, `sub`, `mult`, `succ` e `pred` falham com resultado fora de `-32767..32767`, e a memória de dados tem 1024 palavras. O heap e os saltos calculados (`JUMPI`, `CALLI`) ficam fora, porque o gerador não os usa.

## 7. O interpretador da TAM do livro

O interpretador que o professor indicou para o projeto é o das Triangle Tools 2.1 (Watt e Brown, *Programming Language Processors in Java*), que lê código objeto, não a listagem. `src/tam/ObjectCode.java` monta a listagem nesse formato, o de `TAM.Instruction.write`: quatro `int` por instrução, `op`, `r`, `n` e `d`, com os números de `TAM.Machine` (`LOAD` é 0 e `HALT` é 15; `CB` é 0, `SB` 4, `ST` 5, `LB` 8). No `CALL`, `n` é o registrador do static link; na chamada de primitiva, `r` é `PB`, `d` é o deslocamento dela (`add` é 8, `putint` 26) e `n` é `SB`, como no compilador Triangle. `compiler.Main` grava o `.obj` ao lado do `.tam`.

`testa-triangle.sh` roda cada programa de `test/geracao/` e os dois da apresentação no `TAM.Interpreter` do livro e no nosso, e confere a saída byte a byte e o término normal (`test/saida-triangle.txt`). Foi essa conferência que mostrou os limites da TAM do livro: com palavras de 32 bits, o `fat(10)` de `g02_fat` e as contas de `double` de `g09_double` e da apresentação estouravam lá. Por isso o `fat` foi trocado por `fat(7)`, o `*` e o `/` de `double` viraram rotinas (seção 2) e o nosso interpretador passou a ter os mesmos limites.

## 8. Erros na apresentação

Os erros léxicos e sintáticos saem juntos, numa passada só: o scanner segue depois de um erro léxico e o parser se recupera em modo pânico (`apresentacao/1-erro-lexico.txt` e `2-erro-sintatico.txt`). Os erros semânticos não podem sair na mesma passada que esses: a análise contextual do CP5 só roda sobre a árvore de um programa sem erro léxico nem sintático. Por isso a apresentação tem um programa para cada fase. Corrigimos aqui um defeito do CP5: o relatório da análise não mostrava os erros léxicos (o programa era rejeitado, mas só os sintáticos apareciam).
