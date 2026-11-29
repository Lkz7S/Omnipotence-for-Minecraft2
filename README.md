# Onipotência ⚡👑

Mod para **Minecraft 1.21.1** com **NeoForge** que te transforma num deus.

## Como virar Onipotente

1. Pegue o item **Onipotência** (símbolo do infinito dourado):
   ```
   /give @s onipotencia:omnipotence
   ```
   Também está na aba "Onipotência" do criativo.
2. Clique com o botão direito com ele na mão. Você se **transforma**: levita, cai um raio, aparecem partículas e "∞ ONIPOTENTE ∞" na tela.
3. A transformação é **permanente**: continua mesmo se você morrer ou sair do mundo.
4. Você recebe o **Infinito** (símbolo animado com as cores do arco-íris). Ele nunca se perde: se você morrer, volta para o inventário quando renascer.

## O Infinito: a tela de desejos

Clique direito com o Infinito abre uma tela parecida com o chat. **O que você escrever acontece.**
Nenhum poder vem automático: você pede o que quiser.

| Você escreve | Acontece |
|---|---|
| `voar` / `parar de voar` | Liga/desliga o voo (continua ligado mesmo depois de morrer) |
| `invencivel` / `vulneravel` | Liga/desliga a invencibilidade |
| `criativo`, `sobrevivencia`, `espectador`, `aventura` | Muda o modo de jogo |
| `curar`, `comida`, `xp`, `consertar` | Cura, enche a fome, +100 níveis, conserta os itens |
| `super forca`, `super velocidade`, `super pulo`, `minerar rapido`, `visao noturna`, `respirar na agua`, `invisivel` | Efeitos infinitos |
| `limpar efeitos` | Remove todos os efeitos |
| `dia`, `noite`, `sol`, `chuva`, `tempestade` | Controla o tempo e o clima |
| `raio`, `explosao`, `teleportar` | Acontece no ponto para onde você está olhando |
| `matar monstros` | Julgamento Divino: mata todos os monstros num raio de 64 blocos |
| `espada de diamante`, `diamante 64`, `64 diamantes` | Ganha o item (pelo nome que aparece no jogo) |
| `invocar lobo 3`, `zumbi` | Invoca criaturas na sua frente |
| `/time set day`, `give @s elytra`, qualquer comando | Executa com poder máximo, **mesmo sem cheats** |
| `desativar` | Deixa de ser onipotente |
| `ajuda` | Mostra a lista no chat |

Também entende prefixos como "quero voar", "me dá uma maçã dourada" ou "eu quero dia".
Acentos não importam. **Setas ↑↓** navegam pelo histórico de desejos.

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
  Desejos.java              interpreta as palavras e comandos da tela de desejos
  EstadoOnipotente.java     o que fica salvo no jogador (onipotente, voo, invencível)
  ModAttachments.java       salva esse estado (sobrevive à morte)
  ModItems.java             registro dos itens
  ModCreativeTabs.java      aba do criativo
  OnipotenciaEvents.java    voo, invencibilidade, Infinito ao renascer, poderes da Coroa
  client/TelaDesejo.java    a tela do Infinito
  client/Interpretador.java transforma nomes de itens/criaturas em /give e /summon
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
