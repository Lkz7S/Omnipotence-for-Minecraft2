# Onipotência ⚡👑

Mod para **Minecraft 1.21.1** com **NeoForge** que te transforma num deus.

## Como virar Onipotente

1. Pegue o item **Onipotência** (símbolo do infinito dourado):
   ```
   /give @s onipotencia:omnipotence
   ```
   Também está na aba "Onipotência" do criativo.
2. Clique com o botão direito com ele na mão. Você se **transforma**: levita, cai um raio, aparecem partículas e "∞ ONIPOTENTE ∞" na tela. A Onipotência vira o **Infinito** na sua mão.
3. A transformação é **permanente**: continua mesmo se você sair do mundo.
4. O **Infinito** (símbolo animado com as cores do arco-íris) nunca se perde. E mesmo sem ele, a **tecla I** abre a tela de desejos (dá pra trocar a tecla em Opções → Controles → Onipotência).

## O Infinito: a tela de desejos

Clique direito com o Infinito (ou tecla **I**) abre um chat separado. **O que você escreve acontece**, e a resposta aparece ali mesmo.
Nenhum poder vem automático: você pede o que quiser, do jeito que falaria.

### Ele entende frases de verdade
- **Frases inteiras:** "quero ficar invencível", "me deixa voar", "me leva pro nether", "faz ser dia"
- **Negação:** "não quero mais voar", "para de chover", "tira a super velocidade", "sair do criativo"
- **Vários pedidos de uma vez:** "parar de voar e me dá uma espada de diamante", "voar, invencível e 64 diamantes"
- **Plural, números e erros pequenos:** "3 maçãs douradas", "dez pães", "um pack de esmeraldas", "invensivel", "espada de diamente"
- **Qualidades:** "picareta encantada inquebrável", "espada suprema" (encantamentos nível 255), "lobo domado", "5 vacas bebê", "zumbi gigante"
- Acentos e maiúsculas não importam.

### Exemplos do que dá pra pedir

| Tipo | Exemplos |
|---|---|
| **Poderes** | voar · parar de voar · voo rápido · invencível · vulnerável · gigante · gigante 10 · pequeno · tamanho normal · sem gravidade · alcance infinito · vida máxima 100 |
| **Corpo** | curar · comida · xp 500 · super força · super velocidade · super pulo · minerar rápido · visão noturna · respirar debaixo d'água · invisível · brilhar · limpar efeitos |
| **Qualquer efeito** | regeneração 5 · levitação · super regeneração · tirar lentidão · curar veneno |
| **Itens** | espada de diamante · 64 diamantes · élitros · livro encantado · picareta encantada inquebrável |
| **Item na mão** | encantar · encantar supremo · encantar com afiação 50 · afiação 10 · inquebrável · duplicar · encher · consertar |
| **Criaturas** | invocar lobo domado · 3 lobos · zumbi gigante · 5 vacas bebê · dragão do end |
| **Matar** | matar zumbis · matar monstros (Julgamento Divino) · matar tudo |
| **Mundo** | dia · noite · meio-dia · meia-noite · parar o tempo · voltar o tempo · sol · chuva · tempestade |
| **Regras** | pacífico · fácil · difícil · manter inventário · câmera lenta · acelerar o jogo · velocidade normal |
| **Destruição** | raio · raio 10 · explosão 20 · chuva de meteoros · chuva de diamantes · chuva de porcos · colocar bloco de ouro |
| **Viagem** | teleportar (para onde você olha) · tp 100 64 200 · nether · end · mundo normal · spawn · casa · subir · plataforma |
| **Comandos** | qualquer comando, com ou sem `/`: `time set day`, `give @s elytra`, `effect give @s speed`... funciona **sem cheats** |
| **Outros** | status · ajuda · desativar onipotência |

Itens, criaturas, efeitos e encantamentos são achados **pelo nome que aparece no seu jogo** (português, inglês...).
**Setas ↑↓** navegam pelo histórico e a **roda do mouse** rola a conversa.

### Imortalidade absoluta
Com `invencível` ligado, **nada** te mata: dano, `/kill`, vazio, fome, afogamento, explosão... Sua vida fica sempre cheia.
Se você cair no vazio, é levado de volta para cima (se não houver chão, o mod cria uma plataforma de obsidiana).
Para desligar: `vulnerável` ou "não quero mais ser invencível".

---

## Itens extras

### 🔱 Cetro da Onipotência
- **Clique direito**: usa o poder atual no ponto para onde você está olhando (até 128 blocos)
- **Shift + clique direito**: troca de poder

| Poder | O que faz |
|---|---|
| ⚡ Raio | Cai um raio onde você olha |
| 💥 Explosão | Explosão mais forte que TNT |
| 🌀 Teletransporte | Te leva instantaneamente até onde você olha |
| ☀️ Julgamento Divino | Mata todos os monstros num raio de 48 blocos |
| 🐣 Gênesis | Cria 5 animais aleatórios |
| 🌙 Senhor do Tempo | Alterna entre dia e noite e limpa o clima |

**Receita:** bloco de diamante, estrela do Nether, bloco de diamante / vara de blaze no meio / vara de blaze no meio

### 👑 Coroa da Onipotência
Enquanto estiver **em qualquer lugar do inventário**:
- Invencível (só o `/kill` e o vazio te afetam)
- Voo como no criativo
- Regeneração V, Resistência V, Força X, Pressa X, Velocidade III, Visão Noturna, Respiração Aquática, Resistência ao Fogo e Saturação

**Receita:** diamante, estrela do Nether, diamante / 3 blocos de ouro

### 🍎 Fruto Proibido
Recupera toda a vida e a fome, e dá 2 minutos de Absorção X, Regeneração III, Resistência III, Força III, Velocidade II, Resistência ao Fogo e Brilho.

**Receita:** maçã dourada cercada por 8 diamantes

Todos os itens também aparecem numa aba própria do modo criativo.

---

## Como compilar pelo GitHub

1. Crie um repositório novo em https://github.com/new (pode ser público ou privado).
2. Na página do repositório, clique em **"uploading an existing file"** e arraste **todo o conteúdo** desta pasta (não a pasta em si, e sim o que tem dentro dela).
   - ⚠️ A pasta `.github` começa com ponto e pode ficar oculta no Mac/Linux. Confira se ela subiu. Se não tiver subido, use **Add file → Create new file**, digite o caminho `.github/workflows/build.yml` e cole o conteúdo do arquivo.
3. Clique em **Commit changes**.
4. Abra a aba **Actions**. A compilação começa sozinha e leva uns 3 a 5 minutos.
5. Quando ficar verde ✅, clique na execução e baixe **onipotencia-mod** em *Artifacts*. Dentro do zip está o `onipotencia-1.0.0.jar`.
6. Coloque o `.jar` na pasta `mods` de uma instalação do Minecraft 1.21.1 com NeoForge.

Toda vez que você alterar algum arquivo no GitHub, ele compila de novo automaticamente.

## Como testar no próprio PC (opcional)
Com o Java 21 instalado:
```
./gradlew runClient      (Linux/Mac)
gradlew.bat runClient    (Windows)
```

## Estrutura
```
src/main/java/com/onipotencia/
  Onipotencia.java          classe principal do mod (registros e pacotes de rede)
  Desejos.java              o "cérebro": entende frases, negação, números e executa os poderes
  EstadoOnipotente.java     o que fica salvo no jogador (onipotente, voo, invencível)
  ModAttachments.java       salva esse estado (sobrevive à morte)
  ModItems.java             registro dos itens
  ModCreativeTabs.java      aba do criativo
  OnipotenciaEvents.java    voo, invencibilidade, Infinito ao renascer, poderes da Coroa
  client/TelaDesejo.java    a tela do Infinito (chat com respostas)
  client/ClientSetup.java   tecla I para abrir o Infinito
  client/ClientHooks.java   recebe as respostas do servidor
  client/Interpretador.java acha itens/criaturas/efeitos/encantamentos pelo nome e divide vários pedidos
  network/                  pacotes entre cliente e servidor
  item/OmnipotenceItem.java a transformação
  item/InfinitoItem.java    abre a tela de desejos
  item/CetroItem.java       os 6 poderes do Cetro
  item/CoroaItem.java
  item/FrutoProibidoItem.java
src/main/resources/
  META-INF/neoforge.mods.toml        informações do mod
  assets/onipotencia/lang/           traduções (pt_br e en_us)
  assets/onipotencia/textures/item/  texturas 16x16
  data/onipotencia/recipe/           receitas
```
