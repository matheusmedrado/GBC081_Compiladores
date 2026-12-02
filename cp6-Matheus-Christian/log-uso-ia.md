# Log de uso de ferramentas de IA

- **Disciplina:** GBC081 - Compiladores
- **Trabalho:** Checkpoint 6, gerador de código TAM e compilador completo
- **Integrantes:** Matheus Medrado Ferreira e Christian Silva Rodrigues
- **Ferramentas usadas:** ZCode (agente de programação com IA), durante o desenvolvimento

## Como a IA foi usada

O Checkpoint 6 fecha o compilador: o gerador de código (`src/codegen/`) traduz a AST já decorada pelo CP4 e verificada pelo CP5 para instruções TAM nos esquemas das Aulas 16 a 18, e o projeto ganha um interpretador próprio (`src/tam/`) e um segundo formato de saída, o código objeto da TAM do livro, para rodar no `Triangle-2.1.jar` que o professor indicou.

As decisões de projeto e cada esquema de código são nossos: estão em `gerador-design.md`, e os desvios do plano do CP5 (o `double` em ponto fixo de uma palavra e os literais `string` no início da pilha global) nós mesmos identificamos, comparamos com a alternativa e justificamos nas seções 2 e 3 daquele documento. As saídas e as listagens esperadas de `test/esperado-geracao/` e `apresentacao/esperado/` foram escritas à mão a partir dos esquemas, **antes** de rodar o gerador.

A IA entrou em sete pontos de apoio, todos da coluna "pode usar" da tabela do professor: a **dúvida conceitual** sobre a convenção de chamada da Aula 17 e sobre o `d` do `RETURN`, o **esclarecimento de Java** na listagem formatada com `String.format`, a **depuração** de três mensagens de erro e de um desvio do esquema no `&&`/`\|\|`, o **esqueleto de rotina** para `putdouble` e para as rotinas de ponto fixo, e a **estrutura de um teste de unidade** que monta um programa pela `Compiler.compile` sem parser nem arquivo. Nenhuma sugestão foi incorporada sem ser lida, conferida contra o `gerador-design.md` e testada nas sete suítes.

## O que fizemos, por etapa

### Convenção de chamada e esquemas (`gerador-design.md`, seção 1)

- **O que fizemos:** os esquemas da tabela da seção 1 (expressão deixa uma palavra, comando deixa a pilha como estava, declaração deixa as palavras que alocou), o curto-circuito com saltos, o `if` e o `while` com backpatching e o `RETURN(n) d`.
- **Onde a IA entrou — dúvida conceitual, sem gerar código:** perguntamos a convenção de chamada da Aula 17 (como o static link e os parâmetros ficam abaixo do cabeçalho de três palavras) e o que são o `n` e o `d` do `RETURN`. A resposta só nos ajudou a conferir a leitura dos slides.
- **Como usamos:** fixamos `n = 1` na função e `0` no procedimento, e `d = número de parâmetros`. Com `n` parâmetros, o primeiro fica em `(i − n)[LB]` e as locais começam em `3[LB]`; o caso fica travado em `g01_dif.txt` (`a` em `-2[LB]`, `b` em `-1[LB]`). Como as funções não se aninham (gramática do CP2), o static link de toda chamada é `SB`, inclusive na recursão (`g02_fat.txt`, `CALL(SB) 1[CB]` dentro do próprio corpo).

### Backpatching e listagem (`src/codegen/Emitter.java`)

- **O que fizemos:** o `Emitter` dos slides, com saltos para frente saindo com destino `-1` e remendados no `place`, e a listagem no formato `OP(n) d[r]` com o endereço do comentário.
- **Onde a IA entrou — Java:** pedimos como formatar a listagem alinhada numa coluna só, com `String.format`, sem montar a string na mão.
- **Como usamos:** adotamos `String.format("%-18s ; %d%n", t, a)` no `dump()`; o formato do `OP(n) d[r]` e a regra de `listing()` recusar rótulo sem `place()` são nossos e estão travados em dois testes do `CodeGenTest` ("backpatching do if" e "listing() recusa rótulo sem place").

### Curto-circuito `&&` e `\|\|` (`CodeGen.logic`)

- **O que fizemos:** `a && b` → `a; JUMPIF(0) f; b; JUMP h; f: LOADL 0; h:` e `a \|\| b` → `a; JUMPIF(1) t; b; JUMP h; t: LOADL 1; h:`.
- **Onde a IA entrou — depurar um desvio do esquema:** no primeiro rascunho os dois lados da expressão eram gerados antes do `JUMPIF`, e o lado direito rodava mesmo quando não devia (a divisão por zero de `g07_curto_circuito.txt` estourava). Descrevemos o comportamento e a IA apontou que o `JUMPIF` tem de vir **depois do lado esquerdo e antes** de gerar o direito.
- **Como usamos:** reorganizamos o `logic()` para gerar `left`, depois o salto, depois `right`. `g07_curto_circuito.txt` confere que o `&&` evita a divisão por zero e o `\|\|` não chama a função do lado direito.

### `double` em ponto fixo e as rotinas `multfixo` e `divfixo` (`gerador-design.md`, seção 2)

- **O que fizemos:** a escolha do `double` de uma palavra com fator 100 (em vez das duas palavras do plano do CP5) e o argumento de que o esquema direto da Aula 16 (`mult` e depois `LOADL 100; CALL div`, ou `LOADL 100` antes do `mult`) estoura a palavra de 16 bits em `1.25 * 3.0` (`125 · 300 = 37500`).
- **Onde a IA entrou — esqueleto de rotina (boilerplate) e uma dúvida conceitual:** pedimos o esqueleto de uma rotina que calculasse `x·y/100` sem o produto intermediário e perguntamos por que separar `x` em parte inteira e fracionária resolve. A rotina sugerida eu comparei com a ideia do `divfixo` e ajustei.
- **Como usamos:** `multfixo` separa `|x| = 100·xi + xf` e soma `|x|·yi + xi·yf + xf·yf/100`; `divfixo` soma `(|x|/|y|)·100` e `floor(r·100/|y|)`, com `r = |x| % |y|`, e a segunda parcela sai de 100 somas de `r` módulo `|y|` para nunca calcular `r·100`. Quem decide o sinal é `signAndAbs()`/`applySign()`, escritos por nós. A conta fica travada em `g09_double.txt` (perto dos limites) e nos testes do `CodeGenTest`.
- **Um erro que a IA introduziu e nós corrigimos:** o esqueleto sugerido usava `|y| - r` para testar o "vai um" da divisão; sem o `r` separado, a subtração podia dar negativo e estourar a palavra. Trocamos pela comparação `acumulador >= |y| - r`, sem calcular a soma, e documentamos no comentário do `divfixo`.

### `putdouble` e `putstr` da biblioteca (`CodeGen.putdouble`, `CodeGen.putstr`)

- **O que fizemos:** as rotinas de saída, geradas depois do `HALT` e só quando o programa as usa.
- **Onde a IA entrou — esqueleto e um teste à mão (a nossa, não a dela):** pedimos o esqueleto do `putdouble` (sinal, parte inteira, `.`, duas casas) e o do laço do `putstr` com `LOADI`. A saída esperada de cada um foi calculada por nós.
- **Como usamos:** `putdouble` escreve `-` quando `x < 0`, a parte inteira por `div 100` e depois os dois dígitos por `mod 10` e `div 10`. O `putstr` percorre `[n, c1..cn]` com o índice em `3[LB]` e um laço `i < n`. Os literais `string` são juntados antes por `StringPool` (passada que escrevemos) e postos no começo da pilha global, porque o endereço da primeira global só pode ser dado depois de saber quantas palavras os literais ocupam.

### Interpretador próprio (`src/tam/Machine.java`)

- **O que fizemos:** o laço busca-executa da Aula 15 com as primitivas de aritmética, lógica e E/S, o `--trace` e a pilha final depois do `HALT`, seguindo os limites da TAM do livro (palavras de 16 bits e 1024 palavras de memória).
- **Onde a IA entrou — esclarecer uma mensagem de erro do Java:** o interpretador tratava palavra `PUSH`-ada como zero, e um `LOAD` de variável sem valor passava silencioso. O parâmetro `defined[]` foi a solução; perguntamos o efeito de comparar `char` e `int` no `boolean[]` e o porquê de `ArrayIndexOutOfBounds` no `memory[st]`. Foi também aqui que pedimos uma leitura de uma `StackOverflowError` que aparecia na recursão profunda antes de aumentarmos o limite de passos.
- **Como usamos:** `PUSH` marca a palavra como sem valor, e ler uma dessas é erro de execução (não zero por acaso); dividir por zero, sair da pilha e passar de 10 milhões de instruções também param com mensagem. O `Result` e a formatação do `--trace` (palavra sem valor aparece como `?`) são nossos.

### Código objeto da TAM do livro (`src/tam/ObjectCode.java`)

- **O que fizemos:** a tradução da listagem para o formato de `TAM.Instruction` (quatro `int`: `op`, `r`, `n`, `d`) e a numeração de `TAM.Machine` no lugar dos nomes de registrador.
- **Onde a IA entrou — dúvida conceitual e uma conferência:** perguntamos a ordem dos quatro `int` no `TAM.Instruction.write` e como a chamada de primitiva codifica `r`, `n` e `d`.
- **Como usamos:** na primitiva, `r = PB`, `d = deslocamento` (`add` 8, `putint` 26) e `n = SB`, como no compilador Triangle; na chamada de rotina, `n` é o registrador do static link. Os números de `CB = 0`, `SB = 4`, `ST = 5`, `LB = 8` foram conferidos rodando o `.obj` no jar do professor, não aceitos de memória.

### Testes do gerador (`test/codegen/CodeGenTest.java`)

- **O que fizemos:** um teste por item (o `Emitter`, o interpretador com os exemplos da Aula 15, os limites da TAM do livro, o código objeto instrução por instrução, o `*` e o `/` de `double` perto dos limites e, para cada programa de `test/geracao/`, a saída e a pilha final; em quatro deles, também a listagem inteira escrita à mão).
- **Onde a IA entrou — estrutura de teste:** pedimos a forma de um teste de unidade que monta um programa pela `Compiler.compile`, direto na string, sem parser nem arquivo em disco.
- **Como usamos:** esse helper virou os métodos `run`/`program`/`presentation` de `CodeGenTest`; replicamos o padrão para os limites (`add` fora de `-32767..32767`, memória de 1024 palavras, o `fat(10)` que estoura) e para a comparação byte a byte do `.tam` com o `.obj`.

## O que o professor pediu e como tratamos

A tabela do enunciado separa o uso "bom" do uso "ruim". O que fizemos, em cada linha:

| Ponto | O que era o risco | O que fica no trabalho |
|---|---|---|
| **Dúvida conceitual** (regras de compatibilidade, tipo de erro) | um BO das regras vira uma resposta errada | as regras ficam em `gerador-design.md` e `tipos-design.md`; a IA só foi consultada para conferir leitura de slide, não para escrever regra |
| **Esclarecer Java / depurar uma mensagem pontual** | copiar o erro e colar a correção sem entender | cada mensagem está citada acima (o `String.format`, o `char` no `boolean[]`, o `StackOverflowError`) com a causa e a solução que aplicamos |
| **Gerar boilerplate** (construtores, esqueleto de teste) | o professor pede "esqueleto", não "o código" | a busca é pronta do projeto; usamos esqueleto de rotina (`putdouble`, `putstr`, `multfixo`) e de teste, e nenhum deles foi copiado inteiro |
| **Verificador completo sem regra escrita antes** | o pior caso: pedir o verificador e não ter regra | **não fizemos**: as regras da seção 1 de `gerador-design.md` e as saídas de `test/esperado-geracao/` foram escritas **antes** de qualquer geração |
| **Saídas esperadas geradas a partir do programa / do verificador** | a saída esperada vira a saída do próprio gerador | as listagens de `g01`, `g02`, `g04`, `g05` e a de `5-funcao-main` foram escritas **à mão** a partir dos esquemas, e só depois comparadas com o que o gerador produziu |
| **Texto das decisões sem o grupo ter decidido** | a justificativa parece de outra pessoa | as decisões e a revisão do plano do CP5 são do grupo, em `gerador-design.md`, seções 2 e 3 |

---

## Resumo das interações

| # | Categoria | Prompt / objetivo | Uso real / decisão do grupo |
|---|---|---|---|
| 1 | Dúvida conceitual | Convenção de chamada da Aula 17: static link e parâmetros abaixo de `(ln + 3)`; `n` e `d` do `RETURN`. | Confirmamos a leitura dos slides e travamos nos esquemas da seção 1. |
| 2 | Java | Como alinhar a listagem numa coluna com `String.format`. | Adotamos `"%-18s ; %d%n"` no `dump()` do `Emitter`. |
| 3 | Depurar | O lado direito de `&&`/`\|\|` era gerado antes do salto e sempre executava. | Reorganizamos `logic()`: esquerdo, salto, direito. |
| 4 | Dúvida + boilerplate | Por que separar parte inteira e fracionária evita o estouro do `1.25 * 3.0`; esqueleto de `x·y/100`. | Esqueleto virou base de `multfixo`; o `divfixo` e o sinal são do grupo. |
| 5 | Boilerplate | Esqueletos de `putdouble` (sinal, inteiro, `.`, casas) e do laço de `putstr`. | Só o esqueleto; saída esperada calculada por nós. |
| 6 | Java / depurar | Efeito de `char` em `boolean[]` e a `StackOverflowError` da recursão profunda; ler palavra sem valor como zero. | Adotamos `defined[]` (leitura de palavra sem valor é erro) e o limite de passos. |
| 7 | Dúvida conceitual | Ordem dos quatro `int` de `TAM.Instruction` e a codificação da chamada de primitiva. | `r = PB`, `d = deslocamento`, `n = SB`; conferido no jar do professor. |
| 8 | Boilerplate | Esqueleto de teste de unidade com programa em string, sem parser. | Virou os helpers de `CodeGenTest`; replicado para os limites da TAM. |

---

## O que não foi feito com IA

1. **As decisões e os esquemas de código:** a tabela da seção 1, o curto-circuito, o `if`/`while` com backpatching, o `RETURN(n) d` e as duas revisões do plano do CP5 (o `double` de uma palavra e o `string` no início da pilha) são do grupo, justificados em `gerador-design.md`.
2. **As saídas esperadas:** cada arquivo de `test/esperado-geracao/` e `apresentacao/esperado/` (incluindo as listagens `.tam` escritas à mão de `g01`, `g02`, `g04`, `g05` e `5-funcao-main`) foi escrito a partir dos esquemas, antes de rodar o gerador.
3. **A conferência no interpretador do livro:** os 16 programas de `testa-triangle.sh` foram rodados no `Triangle-2.1.jar` baixado do site dos autores; a saída de cada um bate byte a byte com a do interpretador do projeto e termina em `Program has halted normally.` (`test/saida-triangle.txt`, e a mesma conta foi refeita na entrega). Foi essa conferência que nos mostrou os limites da TAM do livro e levou a trocar o `fat(10)` por `fat(7)`.
4. **Nenhum trecho de código foi integrado sem inspeção:** todo código sugerido foi lido, adaptado ao padrão do projeto e testado contra as sete suítes (319 testes, todos passando, em `test/saida-testes.txt`).

---

## Declaração

Declaramos que todo o conteúdo deste trabalho foi lido, compreendido e é de nossa responsabilidade, e que este log descreve com sinceridade o uso das ferramentas de IA listadas acima.

- Matheus Medrado Ferreira, 02/12/2026
- Christian Silva Rodrigues, 02/12/2026
