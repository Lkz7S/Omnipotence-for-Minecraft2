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
   **Só existe um Onipotente por mundo.** Enquanto ele existir (mesmo desconectado), ninguém mais consegue usar a Onipotência. Quem já estava onipotente de antes perde a onipotência ao entrar, se a vaga for de outro. A vaga fica livre quando ele abdica ("virar mortal"). `/onipotencia quem` diz quem é; `/onipotencia liberar` (operador) libera a vaga.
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
- **Verbos em qualquer forma:** "apague", "apagar", "apaga"; "remova", "tire", "devolva", "inverta", "coloque", "crie", "destrua", "restaure"...
- Acentos e maiúsculas não importam.
- **Alguma coisa não funcionou?** Escreva **"diagnóstico"**: o mod mostra a versão, se as dimensões carregaram, se o limite de dano foi tirado, sua resistência, sua gravidade, se o tempo está parado e em qual camada W você está.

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
| **Tempo** | parar o tempo · voltar o tempo · dia eterno · dia · noite · meio-dia · meia-noite |
| **Clima** | sol · chuva · tempestade |
| **Sem limites** | dano infinito · dano 1e100 · vida infinita · vida 100^100 · alcance infinito · alcance 1000 · hitbox 5 · hitbox dos monstros 10 |
| **Regras** | pacífico · fácil · difícil · manter inventário · câmera lenta · acelerar o jogo · velocidade normal |
| **Destruição** | raio · raio 10 · explosão 20 · chuva de meteoros · chuva de diamantes · chuva de porcos · colocar bloco de ouro |
| **Viagem** | teleportar (para onde você olha) · tp 100 64 200 · nether · end · mundo normal · spawn · casa · subir · plataforma |
| **Comandos** | qualquer comando, com ou sem `/`: `time set day`, `give @s elytra`, `effect give @s speed`... funciona **sem cheats** |
| **Outros** | status · ajuda · desativar onipotência |

**Setas ↑↓** navegam pelo histórico e a **roda do mouse** rola a conversa.

### 🌎 Português, English, Español
O Infinito entende os três idiomas e **responde no idioma do seu jogo**:
- 🇧🇷 "quero voar", "parar o tempo", "dano infinito", "me dá uma espada de diamante"
- 🇺🇸 "I want to fly", "stop time", "infinite damage", "give me a diamond sword"
- 🇪🇸 "quiero volar", "detener el tiempo", "daño infinito", "dame una espada de diamante"

Itens, criaturas, efeitos e encantamentos são achados pelo nome que aparece no seu jogo.

### ⏸ Parar o tempo de verdade
`parar o tempo` / `stop time` / `detener el tiempo` (ou "za warudo" 😎):
- Mobs, itens, flechas, TNT, água, lava, redstone e o sol **congelam** (usa o congelamento nativo do Minecraft, o mesmo do `/tick freeze`).
- Jogadores que **não** são onipotentes ficam presos no lugar e não conseguem bater, quebrar, usar nem colocar nada.
- Todo dano que você causa fica **guardado** e acontece de uma vez quando o tempo voltar.
- A tela fica levemente roxa com "⏸ TEMPO PARADO" no topo.
- Para voltar: `voltar o tempo` / `resume time` / `reanudar tiempo`.
- Só quer o sol parado? Use `dia eterno` (congela só o ciclo do dia).

### ♾ Números sem limite
Aceita `1000`, `2 milhões`, `1e100`, `10 elevado a 50`, `100^100^100` e `infinito`/`infinite`/`∞`:
- **Dano do item na mão:** "mude o dano dessa espada para infinito", "dano 1e100", "dano normal". Também dá pra pedir já pronto: "espada de netherite com dano infinito". (O Minecraft trava o dano em 2048; o mod ultrapassa isso.)
- **Vida:** "vida infinita", "aumente minha vida para 1000000", "vida normal". Acima de 512 corações (limite do jogo), o resto vira **vida extra** que absorve o dano primeiro e se regenera. Vida infinita = nada te mata.
- **Alcance para bater:** "alcance 1000", "aumente meu reach para 500 blocos", "alcance infinito", "alcance normal". Acima de 64 blocos o mod faz o ataque por você (até onde você enxerga).
- **Hitbox:** "hitbox 5" (a sua), "hitbox desse mob 3" (o que você está olhando), "hitbox dos monstros 10" (todos os hostis num raio de 64 blocos), "hitbox de todos 2", "hitbox do Steve 4", "hitbox normal". Muda só a caixa de colisão: nem a aparência nem a câmera mudam. Cliente e servidor conferem a hitbox o tempo todo (sem "puxão para trás"), e **hitbox pequena é difícil de acertar**: com hitbox 0.5 três de cada quatro ataques erram; com 0.2, quase todos.

### ∞ Números literais e níveis acima do infinito
O número que você pede é **exatamente** esse número: `dano 2000000000000000` fica 2000000000000000 (não vira "2e15" nem é arredondado), `1e1000` continua 1e1000 e `100^100^100` continua 100^100^100. Número gigante é gigante, mas **finito**: só `infinito` é infinito.

Para dano (item na mão, espada pedida pronta ou a força do seu soco) existem quatro níveis:
- **Finito** (qualquer número): dano normal, sem limite.
- **∞ Infinito** (`dano infinito`): atravessa armadura, encantamentos, efeitos, totem, resistência finita, vida extra finita e **até o modo criativo**.
- **ℵ Transfinito** (`dano transfinito`, `dano mais que infinito`): maior que o infinito. Se a resistência infinita, um chefe ou outro mod segurar o dano ou cancelar a morte, a vida é zerada e a morte acontece mesmo assim.
- **Ω Infinito Absoluto** (`dano infinito absoluto`, `dano absoluto`): não é dano. A vida é escrita como 0 direto no código, a morte é forçada e a criatura some do mundo na hora (o Ender Dragon ainda libera o portal e o ovo). Jogadores vão direto para a tela de morte.

Exemplos: `espada de diamante com dano transfinito`, `espada com dano infinito absoluto`, `força do soco absoluta`.
A única coisa que resiste até ao Absoluto é um Onipotente imortal (a blindagem acima).

### ⚔ Sem limite de dano (nem de armadura)
O mod tira o limite de 2048 do dano de ataque (e de armadura/resistência da armadura), como mods tipo AttributeFix.
"dano 1e100" ou "dano infinito" vale de verdade, e a descrição do item mostra o valor real.
Se outro mod ou um chefe tentar segurar o golpe, o dano onipotente vence: quando o dano da arma passa da vida da criatura, ela cai do mesmo jeito.

### 🛡 Resistência com qualquer número
(No criativo ou com invencível ligado você já não toma dano, então teste no sobrevivência.)
"resistência 1000" = você recebe 1/1000 do dano. "resistência infinita" = nenhum dano. "resistência normal" desliga.
Também em outros: "resistência desse mob 50", "resistência dos monstros 10".

### 👻 Atravessar paredes
"atravessar paredes" / "walk through walls" / "atravesar paredes": você anda através dos blocos como um fantasma, mas o chão continua te segurando.
Agache olhando para baixo para afundar pelo chão; pule dentro de um bloco para subir por ele; voando, atravessa tudo para qualquer lado.
Desde a 1.7 isso é feito por dentro do movimento do jogo: o jogo não te empurra mais para fora dos blocos (o "puxão para trás") e a câmera vê através das paredes.

### 📏 Altura e regeneração sem limite
- **Altura:** "mais alto", "mais baixo", "altura 3", "altura 0.5", "altura desse mob 2", "altura normal". Estica só na vertical: corpo, hitbox e câmera ficam mais altos ou mais baixos (para crescer por inteiro, use "tamanho 3" / "gigante").
- **Regeneração:** "regeneração 1000" = 1000 corações por segundo, para sempre. Aceita qualquer número (2000000000000000, 1e100, infinito); "regeneração constante" também vale. O que passar da vida cheia enche a vida extra. "tirar regeneração" desliga.

### ☠ Remover a alma
"remova a alma desse mob", "tire a alma do zumbi" (o mais perto), "remova a alma dos zumbis" (todos por perto), "remover a alma do Steve", "remover a alma dos monstros".
Não precisa mirar perfeitamente: se a mira passar perto de uma criatura, ela é escolhida.
A vítima perde o controle do corpo (não anda, não ataca, não usa nada) e toma dano que **dobra a cada segundo** (1, 2, 4, 8, 16...). "devolver a alma" desfaz.

### 🌬 Ar e gravidade
- "tirar o ar de todos" / "tirar o ar desse mob": sufocam em qualquer lugar. "devolver o ar" desfaz.
- "vento" (empurra tudo), "puxar" (atrai tudo), "tornado" (joga tudo pro alto).
- "gravidade 0.5", "inverta a gravidade" (cai para cima!), "sem gravidade dos monstros", "gravidade dos porcos invertida", "gravidade desse mob 1".
- Voando você não sente a gravidade: pare de voar para testar.

### 🕳 Apagamento existencial
- **Jogador:** "apagar Steve". Ele some e vira um espírito preso no Limbo (Vazio Absoluto), sem poder renascer nem interagir, mesmo se sair e voltar, até você dizer "restaurar Steve".
- **Uma criatura:** "apague esse mob" (o que você olha) ou "apague o zumbi" (o mais perto). Some sem morrer nem dropar nada, e não volta. Vale para chefes de outros mods: o apagamento não usa o `discard()` (que eles reescrevem para não sumir), e sim o mesmo caminho do Fim de Azathoth. Desde a 1.22 vale também para os chefes que travam a saída do mundo com mixins (como os do Omni-Mobs, que ficavam invisíveis mas continuavam agindo): eles saem direto das listas do mundo (quem age, quem é visto, a seção do chunk), por trás dos métodos que esses mods travam, e não renascem sozinhos. Mirar num pedaço de um chefe grande apaga o chefe inteiro.
- **Os de perto:** "apague os slimes ao meu redor", "apague os zumbis num raio de 10". Só os de perto somem; a espécie continua nascendo.
- **Espécie inteira:** "apagar os zumbis" / "apagar todos os zumbis". Todos somem e **nunca mais nascem** (nem natural, nem ovo, nem spawner, nem comando). "restaurar zumbis" traz de volta.
- **Blocos:** "apagar esse bloco", "apagar pedra" (toda pedra num raio de 16), "apagar tudo num raio de 10".
- "restaurar tudo" desfaz todos os apagamentos.

### 🛡 Transcender o servidor
"transcender servidor" (ou "transcender kick/ban") é uma transcendência como as outras ("transcender tudo" também a inclui; "destranscender servidor" tira). Com ela o servidor deixa de mandar em você:
- **Kick:** nenhum desconectar forçado passa (/kick, kick de outros mods ou chefes, kick por voar ou por ficar parado). Sair por conta própria, a conexão cair e o servidor desligar continuam funcionando.
- **Ban e ban-ip:** não entram na lista. Se você já estava banido, fora da whitelist ou o servidor estiver cheio, entra mesmo assim.
- **Deop e whitelist remove:** não te tiram.
- **Comandos dos outros:** nos comandos de outros jogadores, do console, de blocos de comando e de mods, @a, @p, @e e o seu nome não te acham (por exemplo o `kill @a` de um chefe). Os seus próprios comandos continuam valendo para você.

### ♾ Onipotência contra Metapotência (Omni-Mobs)
O **Metapotent Flashfur** do mod Omni-Mobs não é uma criatura comum: ele mora numa lista protegida do próprio Omni-Mobs, fora do mundo, e deixa no mundo só um "corpo" para os outros mirarem. Enquanto ele existe, o Omni-Mobs também troca o barramento de eventos por um que engole os tiques (por isso Azathoth e outras coisas do mod paravam perto dele). Desde a 1.21 a Onipotência alcança o Flashfur de verdade (com código próprio, nada copiado do Omni-Mobs; sem o Omni-Mobs instalado nada disso faz efeito):
- **Apagamento existencial:** "apague o Metapotent Flashfur" / "apague o flashfur" (pelo nome) ou "apague isso" olhando para ele.
- **Golpe Absoluto:** bater nele com dano absoluto o apaga. Infinito e transfinito não bastam: ele está além do infinito.
- **Azathoth:** se o Flashfur encostar no corpo ou nos tentáculos de Azathoth, é devorado; e o despertar de Azathoth o apaga quando a onda passa por ele. Isso roda direto no tique do servidor, por fora do barramento que o Flashfur sequestra.
- Quando ele some, o Omni-Mobs devolve o barramento normal e tudo do mod volta a andar.

### 🐷 Contra mods que desligam os outros (Pig2 / pig2mod)
O **pig2mod** (Pig2) mexe em todos os outros mods quando o jogo abre e durante o jogo. Desde a 1.24 a Onipotência resiste:
- **Os eventos voltam:** o Pig2 desliga os eventos de todos os outros mods quando sobra um "pedaço da tela" escondido sem o aviso de fim. A Onipotência esconde os corações quando você está inclassificável (o "transcender tudo"), e era isso que fazia ele desligar a tecla I, o dano das armas pedidas e o resto. Agora a Onipotência manda o aviso de fim junto (as contas dele fecham), e um vigia confere 10 vezes por segundo se os eventos dela continuam lá; se outro mod tirar, eles voltam na hora.
- **Os ganchos voltam:** na abertura do jogo o Pig2 apaga os ganchos (@Inject) dos mixins dos outros mods. A Onipotência confere os dela logo depois e devolve o que sumiu (vida e morte, transcendência, atravessar paredes, câmeras...).
- **Os desejos que viram comando não são barrados**, mesmo quando o Pig2 cancela comandos de outros mods ou com o servidor pesado.
- Os itens e as telas da Onipotência não usam mais o que o Pig2 esvazia (métodos com Runnable, itens filhos diretos de Item).
- Quando algo assim acontece, aparece um aviso no chat (uma vez por mundo).

### 🐙 Yog-Sothoth e o Ultimate Abyss
O **Yog-Sothoth** não pode ser invocado, nem apagado, nem nada (pedir isso ao Infinito só recebe uma recusa). Ele aparece sozinho quando o onipotente cai numa **morte contínua**:
- **Quando:** 3 mortes seguidas, cada uma até 20 s depois de voltar à vida, **ou** a mesma causa matando 3 vezes em 3 minutos. Conta morte de verdade, vida zerada direto por outro mod e tela de morte aberta à força por outro mod (presa na tela conta de novo a cada 8 s).
- **O que acontece:** a tela de morte para, e você aparece no **Ultimate Abyss**, o domínio dele: chão invisível, tudo escuro, centenas de universos no céu (em aglomerados, como uma espuma de multiverso), e no centro o Yog-Sothoth, gigante (uns 1100 blocos de largura, a uns 800 blocos de você) e imóvel, **olhando para você**: o rosto dele é a esfera de vidro (o olho), e ele fica virado para quem está no domínio (se você andar, ele te acompanha devagar com o olhar). O corpo é um **modelo 3D de verdade** (60 mil triângulos reduzidos sem estragar a textura, textura 2048×2048 com mipmaps, sem o pedaço de céu que vinha no modelo), com mais 16 tentáculos com ventosas em volta. O núcleo e a esfera ficam parados; os tentáculos do modelo e os extras ondulam devagar. Lá nada te machuca.
- **Ele fala com você no chat** (com falas já escritas): quantas vezes você morreu, o que te matava e qual era a linha de código de outro mod que fazia isso.
- **Depois de uns 50 segundos** você volta para onde estava, e aquela morte contínua foi **apagada do código** para você: o tipo de dano + quem causou, a classe do outro mod que matava e **o mod inteiro dela** (um mod costuma matar por vários caminhos, como o Flashfur do Omni-Mobs). Dano, morte, vida zerada (até escrita direto nos dados, sem setHealth) e tela de morte forçada vindas dali deixam de valer. Isso fica guardado no jogador para sempre (sobrevive à morte e a sair do mundo).
- **Tela de morte presa:** se a tela de morte ficar aberta com você vivo (o "Renascer" não funciona), ela fecha sozinha; se o cliente achar que você morreu e o servidor não, o servidor manda a vida certa e a tela fecha.
- **Cada visita é diferente e te deixa mais forte (Resistência do Abismo).** Ele tem falas próprias para a 2ª, 3ª, 4ª e 5ª visita em diante (conta as mortes desta vez e o total desde a primeira), e cada visita é um nível a mais:
  - **Nível 2:** só **50%** da dor passa, e nenhum outro mod zera a sua vida por fora (sem dano), mesmo um mod que ainda não te prendeu.
  - **Nível 3:** só **25%** da dor passa, e nenhuma morte vinda do código de outro mod vale.
  - **Nível 4:** só **12,5%** da dor passa, e telas de morte abertas à força por outro mod nem aparecem.
  - **Nível 5 em diante:** a dor cai pela metade a cada visita (6,25%, 3,125%...) e **nenhum dano vindo do código de outro mod** te toca.
  - O nível fica guardado no jogador para sempre e aparece no fim da conversa. A onipotência em si não muda: os níveis só se somam a ela.

### 🌌 Os Cósmicos (regras de todos)
- **Hostis com tudo:** caçam jogadores **e mobs** (animais, monstros, aldeões...) para matar; só não atacam os outros cósmicos nem os servos deles.
- **O dano de cada ataque é a própria vida do chefe** (87 octilhões o Herobrine, 55 o Warden, 585 o Steve, 1 a Galinha): finito, mas mata qualquer coisa normal de uma vez. O Onipotente continua imortal.
- **Buraco negro (todos):** cada um cria um buraco negro com disco de acreção que puxa tudo por **10 segundos**, corrói quem chega no centro (com o dano finito do chefe) e colapsa no fim.
- **Invocações:** o Warden Cósmico chama **Wardens normais** (saem do chão já com raiva do alvo), o Herobrine Cósmico invoca o **Herobrine normal** (o Steve de olhos brancos acesos, rápido, que some e aparece atrás de você) e o Steve Cósmico invoca **dois Steves do tamanho de um jogador a cada dois minutos**. Os servos não atacam os cósmicos.

### ✦ Herobrine Cósmico (chefe de 87 octilhões de vida)
"invocar o herobrine cósmico" (ou "2 herobrines cósmicos", ou o **ovo** no inventário criativo, ou `/summon onipotencia:herobrine_cosmico`) abre um portal na sua frente e ele sai flutuando: o dobro do tamanho de um jogador, sempre aceso, com poeira de estrelas e um anel girando na cintura.
- **A skin é a da imagem, em alta e em 3D:** a skin tem 512×512 (8× a normal), com a frente e as costas tiradas direto da imagem (a galáxia no peito, os olhos acesos, as estrelas, os punhos claros), e **cada pixel é um cubinho saltado** (como as camadas 3D das skins): o que brilha mais (estrelas, galáxia) salta mais e brilha por cima.
- **87 octilhões de vida** (87 × 10²⁷). Todo dano tira o valor exato. O golpe de um Onipotente só o derruba de uma vez se o dano da arma passar de toda a vida que ele ainda tem ("dano 1e29" ou "dano infinito" derrubam; "dano 1e20" tira só um pedaço).
- **Super agressivo:** quase não descansa entre um poder e outro, **repete o mesmo poder em sequência** (dois ou três buracos de minhoca seguidos, várias chuvas de meteoros...) e, na última fase, solta uma leva de meteoros junto com cada poder. Dano alto (300 por golpe, e os poderes passam disso).
- **Poderes de verdade no mundo** (nenhum quebra blocos): ✦ **Punho Estelar** · ☄ **Chuva de Meteoros** (rochas em brasa com cauda de fogo, mirando onde você vai estar, explodindo no chão) · ⚫ **Singularidade** (um buraco negro com disco de acreção e anel de fótons, puxando tudo por 5 s e colapsando) · ✷ **Supernova** (uma estrela cresce na frente dele, fica vermelha e explode numa casca de luz) · ✧ **Constelação** (sete estrelas ligadas por linhas que acendem e prendem quem está dentro; duas de uma vez nas fases finais) · ⚡ **Raio de Quasar** (um feixe de luz de verdade que varre o chão; dois feixes cruzando nas fases finais) · ⇅ **Colapso Gravitacional** · ◎ **Buraco de Minhoca** (portais de verdade; ele some e aparece atrás de você, várias vezes seguidas) · ☁ **Nebulosa** (uma nuvem colorida que cega e corrói) · ✺ **Big Bang** (abaixo da metade: tudo escurece, a estrela encolhe até um ponto e uma casca de luz varre 70 blocos).

### ◉ Warden Cósmico (chefe de 55 octilhões de vida, uns 140 blocos de altura)
"invocar o warden cósmico" (ou o **ovo**, ou `/summon onipotencia:warden_cosmico`): o chão treme e ele **sai da terra** uns 90 blocos à sua frente, com a animação do Warden emergindo, em tamanho gigante (o corpo do Warden em 48×: **uns 140 blocos de altura**).
- **A pele é de espaço:** feita na hora a partir das texturas do próprio Warden do jogo (azul-noite, violeta, nebulosas e estrelas), com as veias acesas em ciano e violeta, as pintas pulsando e o coração batendo.
- **55 octilhões de vida**, com a mesma regra do dano exato e do golpe onipotente.
- **Anda por cima de tudo** (passa pelos morros e pelas construções sem quebrar nada) e **cada passo treme o chão** e joga para cima quem estiver perto do pé.
- **Os golpes do Warden, gigantes:** ◉ **Esmagar** (os braços descem e o chão explode em volta do alvo) · ◉ **Estrondo Sônico** (carrega no peito e solta um feixe de anéis que atravessa até 240 blocos, ignorando armadura; **três de uma vez** nas fases finais) · ◉ **Rugido** (ondas que derrubam e escurecem tudo).
- **E os novos:** ◉ **Pisão** (a onda corre 60 blocos pelo chão e joga tudo para cima) · ◉ **Chuva de Almas** (rochas de fogo de alma caindo do céu) · ◉ **Espinhos de Sculk** (saem do chão em fila até cada jogador e um enorme embaixo dele) · ◉ **Fome do Vazio** (as costelas se abrem e um buraco negro no peito puxa tudo num raio de 90 blocos, depois explode) · ◉ **Agarrar** (pega você na mão, aperta e arremessa longe) · e, da metade da vida para baixo, **o coração bate**: cada batida escurece o mundo e uma onda fere em volta.
- Ao morrer, cai e deixa 16 estrelas do Nether, fragmentos de eco e catalisadores de sculk. "matar o warden cósmico" o manda de volta ao vazio.

### ⚡ Steve Cósmico (chefe de 585 octilhões de vida, 50 blocos de altura)
"invocar o steve cósmico" (ou o **ovo**, ou `/summon onipotencia:steve_cosmico`): um raio cai e ele se ergue, o Steve com **50 blocos de altura**, feito de espaço (a pele do Steve virada em cosmos na hora, **em alta, 512x512**: camisa de nebulosa ciano, calça de galáxia índigo, rosto de nebulosa magenta-violeta, cabelo de vazio estrelado, uma **galáxia em espiral no peito**, estrelas com brilho em cruz e olhos acesos) e **em 3D** (cada pixel um cubinho).
- **585 octilhões de vida** e o dano de cada golpe é essa vida inteira. **O golpe dele passa até pelo modo criativo** (mata no criativo sem precisar de /kill), e ele **resiste ao /kill**.
- ⚡ **Soco** · ⚡ **Investida** (três avanços seguidos, rapidíssimos, atropelando tudo) · ⚡ **Chuva de Raios** (dezenas de raios caindo em quem estiver em volta, sem pôr fogo no mundo) · ⚡ **Feixes de Luz** (dos olhos; dos olhos e das mãos nas fases finais) · ⚡ **Explosões Cósmicas** (estrelas que nascem no ar e explodem em cascas de luz) · ⚡ **Buraco Negro** · ⚡ **Invocar Steves** (dois a cada dois minutos).

### ▣ Notch Cósmico (chefe de vida infinita)
"invocar o notch cósmico" (ou o **ovo**, ou `/summon onipotencia:notch_cosmico`): linhas de código descem do céu e ele é compilado, o dobro do tamanho de um jogador, flutuando, com uma **pele original de espaço e código** (vazio com nebulosa verde, linhas de código descendo pelo corpo, "{ }" aceso no peito, olhos verdes) em 3D e um **anel de código** girando em volta.
- **Vida infinita (∞):** nada finito tira dela, e nem um golpe só infinito (∞ − ∞ continua ∞). Só o que está **além do infinito** (o golpe **ℵ transfinito** ou **Ω absoluto** do Onipotente) o derruba. Resiste ao /kill.
- **Todo ataque dele é dano infinito** (o ∞ do mod: passa pelo criativo, armadura, encantamentos, efeitos e totem).
- **Ritmo:** cada coisa que ele faz leva **no máximo 1 segundo**, e passado esse segundo ele já pode fazer de novo.
- ▣ **Golpe Infinito** (o "M1" dele, uma vez por segundo) · ▣ **/tp** (some e aparece atrás do alvo, e já emenda o golpe) · ▣ **Chuva de Código** (colunas de caracteres caindo em volta do alvo por 4 s; quem fica dentro é apagado) · ▣ **Jaula de Código** (barras de código prendem o alvo; em 2 s ela "compila") · ▣ **delete()** (escreve "delete(alvo);" em cima do alvo, e meio segundo depois ele deixa de existir) · ▣ **Feixe de Dados** · ▣ **Zona de Glitch** (5 s jogando quem está dentro de um lado para o outro, cego e tonto; quando trava, apaga quem ficou) · ▣ **void** (buraco negro de 10 s).
- A barra dele é verde de terminal, com zeros e uns correndo dentro e a vida "∞ / ∞". Ao cair, deixa maçãs douradas encantadas, estrelas do Nether e um bloco de comando.

### 🥚 Galinha Cósmica (chefe de 1 octilhão de vida)
"invocar a galinha cósmica" (ou "2 galinhas cósmicas", ou o **ovo**): uma galinha de uns 4 blocos feita de nebulosa e estrelas, com a crista magenta e o bico dourado acesos.
- **Taca ovos cósmicos:** se o ovo **acerta**, o dano é a vida dela inteira (1 octilhão); se **erra** (cai no chão), nasce ali uma **Galinha Corrompida** (vermelho-escuro e preto, olhos vermelhos acesos, 60 de vida) que sai **bicando o jogador**.
- 🥚 **Bicada** · 🥚 **Ovos Cósmicos** (rajadas de três; mais nas fases finais) · 🥚 **Chuva de Ovos** (ovos jogados para o alto caindo em volta do alvo) · 🥚 **Ovo-Buraco-Negro** (vira um buraco negro de 10 s onde cair).

### 📊 Barras de vida dos chefes
As barras do Herobrine Cósmico, do Warden Cósmico, do Steve Cósmico, do Notch Cósmico e da Galinha Cósmica são desenhadas do nosso jeito (a barra normal some só para eles): raios de luz girando atrás, o nome em negrito com as cores correndo letra por letra, a barra larga com moldura, degradê, estrelas e um brilho que passa, o **rastro branco do dano** (o pedaço que acabou de ser tirado some devagar), a vida exata em cima ("86,99 octilhões / 87,00 octilhões") e a fase embaixo. A do Herobrine é violeta e azul, a do Warden ciano (pulsando no ritmo do coração), a do Steve azul e dourada, a do Notch verde de terminal ("∞ / ∞") e a da Galinha rosa e violeta.

### 🌌 Manipulação de dimensões
- **Viajar:** "vazio" (Vazio Absoluto), "reino celestial" (ilhas flutuantes), além de nether, end e mundo normal.
- **Criar:** "criar uma dimensão de ouro", "criar dimensão de água 100" (100 blocos de altura), "criar dimensão vazia". Até 5 dimensões criadas ao mesmo tempo; o terreno vai se formando à sua volta.
- **Reescrever como uma dimensão é feita:** "trocar netherrack por gelo no nether", "transformar o end em ouro", "trocar pedra por ar no overworld". Vale para o terreno que já existe **e** para o que ainda vai ser gerado. "limpar regras do nether" para de aplicar.
- **Destruir:** "destruir o nether" (pede "confirmar"). Todo mundo lá é expulso, ninguém entra mais, e os arquivos dela são **apagados de verdade** quando o servidor desligar. "recriar o nether" a traz de volta, nova em folha. O mundo normal não pode ser destruído.

### 🧊 Dimensões espaciais da 0ª à 11ª
**Cada dimensão é um mundo de verdade** (como o Nether e o End). Entrar numa dimensão leva você para o mundo dela; ir para outra tira você desta (você nunca fica "na 6ª e na 5ª ao mesmo tempo"). E como são mundos diferentes, **quem está numa dimensão não vê, não toca, não ataca e não é atacado por quem está noutra** — as criaturas da 3ª nem sabem que você existe.

| Dimensão | O mundo | A câmera | Como entrar |
|---|---|---|---|
| **0ª** | Um **ponto**: não há espaço. Você fica travado num lugar só, sem movimento, sem mundo em volta e sem colisão. | Tela preta com **um pixel** no meio (você). | "dimensão zero", "0d" |
| **1ª** | Uma **linha** (só o eixo x). Só existe para frente e para trás; ninguém passa por ninguém. Blocos e criaturas existem só na linha. | **De lado**, sem perspectiva (side-scroller puro); a câmera não vira. Mexa o mouse para a direita/esquerda para olhar para frente/trás. | "primeira dimensão", "1d" |
| **2ª** | Um **plano** (x e z): não há cima nem baixo, ninguém cai, sobe ou pula. Árvores em corte, lagos, rochas com minérios. | **De cima**, sem perspectiva (top-down). **F5**: o plano visto "de lado", como um ser do plano o vê. | "segunda dimensão", "2d" |
| **3ª** | O mundo normal (e qualquer mundo do jogo ou de outros mods). | Normal. | "voltar para a 3D" |
| **4ª** | Ilhas soltas num vazio turquesa. Dentro dela, o eixo **W**: cada valor é uma fatia diferente (as vizinhas aparecem transparentes). | Balança devagar, campo de visão mais aberto. | "quarta dimensão", tecla **Y** (H anda para trás; no W 0 volta para a 3D) |
| **5ª** | Montanhas altíssimas, e o eixo **V**. | Sobe e desce de leve, ainda mais aberto. | "quinta dimensão", **U/J** |
| **6ª** | O mundo **como nasceu**, antes de qualquer mudança. O círculo do tempo: girar mostra o passado deste mundo; 360° volta ao presente. | Inclina junto com o ângulo do círculo. | "sexta dimensão", **R** (girar), "reviver a história", "restaurar o passado" |
| **7ª** | **Dentro da esfera**: cavernas profundas, escuras e azuis. Mergulhando, o mundo se reorganiza. | Fecha conforme você mergulha. | "sétima dimensão", **G** (mergulhar; agachado emerge; no 0 volta para a 3D) |
| **8ª** | O mundo rosa das **representações**: aparência, som, colisão e o que cada bloco solta. | O campo de visão pulsa. | "oitava dimensão", "representação 12 da pedra", "a pedra parece vidro" |
| **9ª** | **Todas as possibilidades lado a lado** (biomas misturados em xadrez), e a superposição: blocos em todos os estados, criaturas em várias versões. | Treme entre possibilidades. | "nona dimensão", "colapsar", "efeito observador" |
| **10ª** | O **mesmo mundo da 3ª**, mas sob os axiomas (abaixo). | Tomba para o lado da gravidade. | "décima dimensão" |
| **11ª** | **Fora do mundo**: uma sala branca sem fim com a **maquete** do mundo de onde você saiu. | Sempre de fora, longe, atrás de você. | "sair do mundo" (abaixo) |

- **Um corpo 3D é incompatível com as dimensões de cima (de propósito):** criaturas da 3ª levadas para lá ("mande esse zumbi para a quinta dimensão") sofrem **cisalhamento dimensional** até morrer ou voltar. As criaturas que nascem num mundo de cima já são feitas para ele. "eleve o zumbi para a 5ª dimensão" dá ao corpo mais dimensões.
- Na 1ª e na 2ª, cada bloco do plano é uma **célula inteira** (da altura de uma criatura): quebrar ou pôr muda a célula toda. **O chão é visível** (você não anda mais pelo nada): na 1ª, uma faixa de quartzo debaixo da linha, com uma luz a cada 16 blocos; na 2ª, grama, areia debaixo dos lagos e pedra debaixo das rochas. O chão não quebra nem explode. Nos mundos criados antes, o chão aparece sozinho em volta de você. O teto e as paredes do tubo da linha continuam invisíveis.
- "voltar para a 3D" (ou "sair da quinta dimensão") leva você de volta ao mundo de onde saiu: perto de onde estava, ou no lugar correspondente se você andou muito.
- "camadas" lista as camadas salvas (fatias de W/V, profundidades); "desativar/ativar/apagar a camada w 2".
- A tela distorce: torce ao girar (6D), dobra ao mergulhar (7D), fica fria noutra fatia (4D/5D), mostra várias imagens na superposição (9D), puxa para o vermelho com as leis passando (10D), fica clara com a grade de um arquivo (11D) e cinza quando a existência está pausada.
- **Para outros mods:** `com.onipotencia.api.EspacoSuperior` (coordenadas, posto, mundo de cada dimensão, bloco visto, possibilidades, registrar um `ProvedorDePossibilidades`) e o evento `MudancaDimensionalEvent`. Os mundos são `onipotencia:dimensao_0` … `onipotencia:dimensao_11`. As coordenadas também ficam no NBT (`onipotencia:w`, `onipotencia:v`, `onipotencia:fase`, `onipotencia:profundidade`, `onipotencia:superposto`, `onipotencia:visao8`, `onipotencia:posto`).
- As 7 fatias-mundo antigas (ilhas flutuantes, cavernas, terreno do Nether...) continuam: "mundo paralelo 2".

**Cada dimensão tem o seu clima**: a névoa, o céu e as nuvens mudam de cor, partículas próprias flutuam no ar, há um som de fundo, e um título aparece ao chegar.

| Dimensão | Clima |
|---|---|
| 0ª | nada: preto |
| 1ª | azul-acinzentado claro, sem céu |
| 2ª | cor de papel, sem céu |
| 4ª | turquesa, poeira de luz, zumbido de farol |
| 5ª | violeta, partículas de portal |
| 6ª | âmbar/sépia (o passado), cinzas, sinos distantes |
| 7ª | azul profundo, névoa bem perto, bolhas |
| 8ª | rosa claro, letras de encantamento, ametista |
| 9ª | arco-íris mudando, poeira de todas as cores |
| 10ª | carmesim, esporos que "caem" para onde a gravidade manda; sem luz: escuridão total |
| 11ª | branco: o vazio de fora do mundo |

#### ⚖ 10ª dimensão: os axiomas
Aqui você não muda blocos nem representações: muda **as regras que dizem o que um bloco é**. O mundo parece o mesmo, mas quem está na 10ª dimensão vive sob outras leis (salvas no mundo):

- **Gravidade em 10 sentidos:** baixo, cima, norte, sul, leste, oeste, **ana** e **kata** (você cai através das fatias da 4ª dimensão), **dentro** e **fora** (cai pela esfera da 7ª). "a gravidade cai para cima", "a gravidade puxa para o leste", "gravidade para ana". A câmera tomba para o lado da queda.
- **Existência:** "a madeira não existe", "minérios não existem", "a água não existe", "o vidro não existe", "a pedra volta a existir" (vale para blocos de outros mods pelo nome, e por categoria: madeira, pedra, terra, areia, folhas, flores, plantas, minérios, vidro, lã, água/lava). Os blocos somem: não aparecem, não seguram, não dá para mirar neles.
- **Tempo não linear:** você e as criaturas voltam alguns segundos de vez em quando, as criaturas engasgam e o céu anda para frente e para trás.
- **A matéria não colide:** só o chão, no sentido da gravidade, segura.
- **A luz não existe** · **o dano cura** (causalidade invertida) · "axiomas" (lista) · "axiomas normais".
- **Hot-swap:** "recarregar a realidade" (ou "hot swap") recarrega dados, receitas, tags, texturas e modelos **sem sair do mundo**, e redesenha tudo.

Entre com "entrar na décima dimensão": as leis valem para tudo o que está no mundo da 10ª dimensão (e os blocos de verdade continuam guardados; revogando o axioma, eles voltam).

#### ◎ 11ª dimensão: fora do mundo
"sair do mundo" (ou "décima primeira dimensão") leva você para fora: uma sala branca sem fim, com a **maquete** do mundo de onde você saiu em cima de uma mesa (1 bloco da maquete = 4×4 blocos do mundo; a coluna vermelha marca onde você estava). Você continua jogando normalmente (mesmo modo de jogo); a câmera fica de fora, atrás de você. Tecla **O** abre o **Observatório**:
- **Pausar a existência:** nada acontece no mundo (tempo, criaturas, blocos, água, fogo, máquinas). Só os jogadores continuam.
- **Editar como um arquivo:** hora, clima, dificuldade, cada criatura do mundo de onde você saiu (apagar, duplicar, trazer para perto de você, congelar), refazer a maquete e uma caixa para escrever qualquer desejo.
- **Duplicar o mundo** e **escolher qual versão é real**: "Já" troca agora os blocos em volta dos jogadores (e de onde quem está fora saiu) pelos da versão, com o conteúdo de baús e fornalhas; "↻" faz a versão inteira virar o mundo quando ele for aberto de novo (o estado de antes fica guardado como cópia de segurança). As versões ficam na pasta do mundo, em `onipotencia_versoes`.
- "voltar para o mundo" devolve você ao lugar de onde saiu.
- Quem ficou preso no modo espectador pela 11ª dimensão da versão 1.11 volta sozinho ao lugar e ao modo de jogo de antes ao entrar no mundo.

### ◉ Azathoth
"invocar Azathoth" chama o deus cego do centro do caos. Ele surge devagar **perto, na sua frente** (as patas da frente ficam a uns 150 blocos), **dormindo**, com **500 blocos de altura**, do alto da cabeça até a ponta dos tentáculos (ou "Azathoth 800" para outra altura). Ele é visto de muito longe, **no lugar e no tamanho de verdade** (chegar perto dele chega perto dele): é desenhado em dois passes, um de longe, com uma projeção própria e atrás do terreno, e um de perto, com o terreno na frente dele quando está na frente. Isso não depende de nenhum mixin, então funciona mesmo com outros mods de renderização (o F3 mostra uma linha "Azathoth: …").
- **O corpo dele** (como no quadro, a forma verdadeira do Onipotente):
  - **Ele não tem cabeça: a cabeça é um buraco negro.** A sombra preta, o anel de fótons, a luz desviada passando por cima e por baixo, e o disco de acreção inclinado, girando, mais claro do lado que vem na sua direção. É ele que ilumina o corpo, com luz quente de cima. Ele puxa o que está perto (dá para fugir, se for rápido).
  - **O pescoço anelado entra no buraco negro**, e dele pende um corpo comprido de carapaça cor de ferrugem, em placas sobrepostas com a borda saliente, encaroçado, com espinhos nas costas e nos lados.
  - **Oito patas compridas, finas e articuladas**, cor de osso, com nós nas juntas, espinhos e garras curvas. Nenhuma toca o buraco negro (ele engoliria a pata): as da frente se erguem em V dos lados dele, as garras curvadas para a frente; as outras se abrem como as de uma aranha, remando devagar.
  - **No peito, um olho em brasa**: uma esfera vermelha acesa por dentro, metida na carne, com raios escuros saindo do meio, a borda de carne enrugada e uma coroa de dentes.
  - **Dezenas de tentáculos e fios** saindo do abdômen, ondulando em S, com as pontas enroladas; andando, eles se arrastam para trás.
  - **As rochas do que ele devorou** giram em volta dele num redemoinho e vão caindo no buraco negro.
  - **Olhos fechados ao longo do corpo**, que só se abrem quando ele acorda.
- **Ele muda de postura, não de corpo:** dormindo, ele balança devagar, inclinado para onde vai; **caçando**, as patas de baixo se esticam para a frente e o olho do peito arde mais; **acordando**, ele se ergue, abre todas as patas, o buraco negro cresce e os olhos do corpo se abrem e pegam fogo.
- **Ele vive sozinho:** vaga pelo território em volta de onde foi invocado, com as pontas dos tentáculos mais compridos raspando no chão e o peito virado para onde vai, **devorando tudo pelo caminho (menos o Onipotente)**. Quase sempre vai atrás de onde tem vida (bichos, aldeões, jogadores), e a cada 5 a 12 segundos estica os tentáculos sozinho e morde criaturas e o chão em volta dele. "Azathoth, pare" o deixa parado; "Azathoth, vague" o solta de novo, com o território em volta de você.
- **O coração dele é uma entidade de verdade**, no meio do peito, com uma caixa de colisão do tamanho de uma casa (12×10; com F3+B a caixa aparece de qualquer distância). Não dá para atacá-la nem mirar nela, e `/kill` não a tira.
- Todos os jogadores no mesmo mundo veem ele no mesmo lugar.
- **A presença:** quem chega perto ouve flautas e tambores monótonos, a tela ondula, as cores se separam e a câmera respira. As criaturas fogem dele; os jogadores perto ficam tontos, a vista escurece em ondas e eles ouvem sussurros.
- **Sem perceber, ele devora:** o que o corpo, as patas e o buraco negro atravessam some, as pontas dos tentáculos abrem sulcos no chão por onde ele passa, e o que entra nele deixa de existir. **O Onipotente nunca é devorado** (nem os corpos dele).
- "dispensar Azathoth" o manda de volta ao caos. Um por mundo (invocar de novo troca o antigo).

- **Ele anda sem tremer:** o servidor manda a velocidade junto com a posição, e o cliente o move igual a cada tique entre um pacote e outro (antes ele andava aos trancos, e o corpo e os tentáculos sacudiam). Os tentáculos de baixo balançam o tempo todo, cada um no seu ritmo, com ondas descendo por eles e as pontas enrolando e desenrolando.

#### 🦑 O Filho de Azathoth
"invocar o filho de Azathoth" (ou "3 filhos de Azathoth") faz ele romper o chão na sua frente, com uma barra de chefe. **Maior que uma casa** (6×13 blocos): um tronco magro e escuro de costelas à mostra, com brasas acesas na espinha; quatro braços ossudos (os de cima erguidos, um de punho fechado; os de baixo abertos, de dedos compridos); a cabeça comprida com a boca em fenda acesa, uma coroa de tentáculos pequenos e um tentáculo que sobe e se enrola lá em cima; tentáculos grandes em arco nas costas; e embaixo, no lugar das pernas, **oito tentáculos enormes e anelados** que se arrastam, erguem a ponta em gancho e pisam um de cada vez. O fogo do chão acende a parte de baixo dele.
- **Ataca tudo e todos, menos o Onipotente** (nem os corpos dele, nem Azathoth). Jogadores primeiro.
- **Passa por cima das construções:** quebra o que não é chão (madeira, tijolo, vidro, lã, plantas...), mas **nunca a terra, a pedra, a areia, os minérios** nem o que está debaixo dos pés dele.
- **Poderes:** de perto, o **golpe de tentáculo** (um tentáculo das costas sobe e esmaga o alvo, abrindo o que está em volta); de longe, **raios** (ergue os dois braços de cima, as mãos acendem e caem três raios), **explosão** (empurra as mãos de baixo; explode no alvo, quebrando as construções e não o chão), **rugido** (joga a cabeça para trás e uma onda derruba e escurece a vista de tudo em volta), **agarrar** (um tentáculo de baixo estica até o alvo e o arrasta) e **espinhos** (bate as mãos no chão e o chão se abre debaixo do alvo).
- 1200 de vida e armadura pesada; os próprios raios e explosões não o ferem. "matar o filho de Azathoth" o manda de volta ao caos.

#### Virar Azathoth (a sua forma verdadeira)
**Tecla Z** (ou "controlar Azathoth"): a tela pisca preta e você abre os olhos como ele. O seu corpo vai para o coração dele, e a câmera é a dele. **Z** de novo (ou "soltar Azathoth") te devolve a forma humana, do lado de fora dele.
- **F5** troca a vista: do buraco negro (a sua cabeça, olhando por cima do próprio corpo, das patas e dos tentáculos), de trás, ou de frente (vendo o peito e o olho dele). A câmera não se afasta mais que a sua distância de renderização (longe disso o jogo não desenha o chão); quanto maior a distância de renderização, mais você vê.
- **WASD, espaço e shift** movem Azathoth para onde você olha (Ctrl: mais rápido), e **o corpo dele se inclina e vira para onde você olha**.
- **Clique esquerdo: devorar ao acaso.** Tentáculos saem dele até pontos do chão e seres ao acaso em volta e mordem: o que é mordido deixa de existir, e o chão some numa cratera irregular. ("Azathoth, devore" faz o mesmo sem virar ele.)
- **Segurar o clique direito por 3 segundos: ACORDAR.** A tela escurece, um olho vai se abrindo no meio e o coração dele bate cada vez mais rápido (soltar antes cancela). ("acordar Azathoth" faz o mesmo na hora.)
- **B: fechar os olhos.** Azathoth é cego: com os olhos fechados a tela fica toda preta (só o chat aparece). B de novo abre.

#### Acordar: o ataque supremo (o Fim)
Quando ele acorda, quem o controlava volta a ver. Todos no mundo leem "AZATHOTH ACORDOU", o mundo treme, a música para e só se ouve o coração dele. Em 4 segundos **todos os olhos se abrem, pegam fogo e olham para você**. Então uma **onda de luz branca** sai dele e atravessa o mundo inteiro (cada vez mais rápida; um clarão quando passa por você): **todo ser deste mundo deixa de existir**, inclusive os que estão em chunks descarregados (ao carregar, eles não voltam). Só o Onipotente (e os corpos dele) fica. Depois ele volta a dormir, e o sonho recomeça (o que nascer depois vive normalmente). Os jogadores vão para a tela de morte e renascem normalmente.

O Fim foi escrito do zero para este mod. Não é dano, é deixar de existir, em camadas:
- **Marca na alma:** um campo na própria criatura. Marcada, o jogo responde que ela está morta para sempre (`getHealth()` = 0, `isAlive()` = falso, `isDeadOrDying()` = verdadeiro), e a blindagem da imortalidade e as leis da Transcendência deixam de valer para ela.
- **Vida 0** escrita direto no dado sincronizado.
- **Jogador:** morte de verdade; se outro mod cancelar a morte, ela é descancelada; se o `die()` for barrado antes de tudo, a tela de morte vai assim mesmo.
- **Criatura:** sai do mundo **sem passar** por `remove()`, `discard()` ou `kill()` (que outros mods podem reescrever): o motivo da remoção é escrito direto no campo e o lugar dela no mundo é desfeito na hora. Sem restos: nada cai e slime não se divide.
- **Conferido:** depois da saída o mod confere se ela saiu mesmo. Se outro mod travou a saída no meio, ela é arrancada à força das listas do mundo, os jogadores recebem o "sumiu" e as barras de chefe dela somem da tela. Quem ficou preso no meio continua sendo alvo (antes, um chefe nesse estado nunca mais era atingido).
- **Caçada:** por 30 segundos quem acabou é procurado; se aparecer de novo no mundo (do mesmo jeito ou com o mesmo UUID), sai de novo.
- **Não volta:** o UUID fica proibido de entrar em qualquer mundo de novo (salvo no mundo). Cópias do mesmo tipo que nascem perto (até 128 blocos) não entram por 1 minuto, e criaturas novas do mesmo mod ali perto (a "segunda fase" de um chefe, os pedaços dele) por 10 segundos.
- O que ele devora (sem querer, ou ao acaso) também passa pelo Fim. Nos tentáculos "ao acaso", **os chefes vêm primeiro** (a etiqueta de chefe que os mods usam, ou 150 de vida ou mais), e o que ele pegou não escapa correndo. Quando ele caça, se houver um chefe por perto, vai atrás do chefe.

Limite honesto: um mod cuja criatura reescreve o próprio `getHealth()`/`isAlive()` sem chamar o do jogo ainda responde o que quiser para quem perguntar a ela; mesmo assim ela é tirada do mundo e não volta.

### 🐺 Metamorfose
"me transforme em um lobo", "virar um creeper", "metamorfose em ghast", "turn me into a warden", "conviérteme en un zombi": **você vira a criatura**. Todos os jogadores te veem como ela (andando, virando a cabeça, atacando, piscando de vermelho quando apanha), sem o seu nome em cima, e **você fica do tamanho dela** (a caixa de colisão e a altura dos olhos acompanham: um morcego é pequenininho, um ghast é enorme). Dá até para virar o Filho de Azathoth. Continua depois de sair do mundo e de morrer. "forma normal" / "voltar à forma humana" desfaz.

### 🩻 Raio X
"raio x" / "xray" / "x-ray": **só os minérios e a bedrock aparecem** (de qualquer mod, com a textura de verdade e acesos), através de tudo, num raio de 64 blocos; o resto do terreno some da sua vista. As criaturas continuam aparecendo. O que você minera some na hora. "desligar raio x" volta ao normal (e ele continua ligado se você sair e voltar).

### ✦ Transmutação e manipulação de entidades
- **Blocos (qualquer um, inclusive de outros mods):** "transforme esse bloco em ouro" (o que você olha), "a água vira lava", "a grama vira obsidiana" (num raio de 16), "transforme toda a pedra num raio de 30 em ar", "transforme tudo num raio de 5 em vidro", "transforme o bloco na minha mão em diamante". Escadas e troncos mantêm a direção. Áreas grandes (até 256 de raio) vão aos poucos, sem travar.
- **Conversão:** "transforme esse zumbi em vaca", "transforme os esqueletos em aldeões", "transforme o dragão em galinha", "transforme esse zumbi em pedra" (vira bloco), "transforme esse bloco em zumbi".
- **Duplicar qualquer entidade:** "duplique esse mob", "duplique os porcos 3 vezes". A cópia leva **todo o NBT** (equipamento, nome, dados de outros mods, até a transcendência); só o UUID é novo. Sem criatura na mira, duplica o item da mão.

### ⚖ Leis do mundo
- "o fogo não queima", "a lava não queima", "a água queima", "a chuva queima", "a água cura", "o fogo cura", "a lava cura".
- "o leite não pode ser bebido", "poções não podem ser bebidas", "ninguém pode comer", "proibir maçã" (qualquer item).
- "explosões não quebram blocos", "sem dano de queda", "mobs não atacam", "todos os mobs atacam".
- **Gravidade a favor do Onipotente** (você nunca é afetado): "gravidade a meu favor" (inimigos esmagados no chão, itens e experiência caem em você), "gravidade puxa para mim 64", "gravidade longe de mim", "gravidade global 3", "gravidade do mundo invertida", "gravidade global normal".
- **Velocidade do tempo:** "velocidade do tempo 3" (3×), "acelerar o tempo 5 vezes", "desacelerar o tempo", "câmera lenta", "jogo normal".
- "leis do mundo" mostra o que está valendo; "leis normais" desfaz tudo. Fica salvo no mundo.

### 🐑 Comportamento das criaturas
- "deixe esse creeper pacífico": não ataca ninguém, não explode, não causa dano.
- "deixe as ovelhas hostis": até vacas, ovelhas e aldeões passam a atacar jogadores.
- "deixe os zumbis neutros": só revidam se apanharem.
- No **plural** ("os creepers", "as ovelhas") vale para a espécie inteira, inclusive as que nascerem depois. No singular, só para aquela.
- "comportamento normal dos creepers" desfaz. "modo pacífico" continua sendo a dificuldade do jogo.

### 👥 Clones e corpos
- "me clone", "crie 3 clones": clones com a sua skin e o seu equipamento, que te seguem e te defendem.
- "crie um corpo poderoso": vida 1000, dano 500, armadura máxima, maior e mais rápido.
- **Trocar de corpo:** "trocar de corpo", "trocar para o corpo poderoso", "trocar para o clone 2", ou **Shift + clique direito** num clone. Você vai para o lugar do corpo e o seu antigo fica onde você estava. No corpo poderoso, você ganha os poderes dele.
- "clones me sigam" · "clones parem" · "clones ataquem" (ou "ataquem os zumbis") · "clones livres" · "lista de clones" · "apagar clones" (ou "apagar o clone 3").
- Até 60 corpos ao mesmo tempo.

### 🎮 Controlar com o cursor
- "controlar esse mob", "controlar os zumbis", "controlar Steve", "controlar os clones".
- Eles vão até **onde você está olhando** (uma marca verde aparece no chão) e atacam **o que você bater**. Mobs que não sabem atacar (ovelha, vaca...) ganham um ataque. Se o lugar for longe, eles vão em etapas; se não houver caminho, vão reto.
- Jogadores controlados não conseguem agir por conta própria. Outro Onipotente não pode ser controlado.
- "controlados parem" · "me sigam" · "sigam o cursor" · "soltar" (ou "parar de controlar").

### 👊 Força e destruição do seu golpe
- "força do meu soco 1000", "golpe infinito", "dano do soco 1e100" (com a mão vazia, "dano 5000" também vale para o soco).
- "empurrão 20": o quanto você arremessa o que bate.
- "destruição 8": **cada clique** abre uma cratera de raio 8 onde você mira (blocos, criaturas, tudo). Raio máximo de 32 por clique. "sem destruição" desliga.

### 🌀 Portais
- "portal para o nether", "portal para 1000 70 -300", "portal para a quarta dimensão", "portal para a W -2", "portal para Steve", "portal para o spawn".
- Tamanho e cor: "portal pequeno / grande / gigante / colossal", "portal azul / vermelho / dourado / verde / ciano / rosa / branco / preto".
- O portal tem moldura de obsidiana chorona e superfície animada, e **do outro lado já aparece o portal de volta**. "portal só de ida" não cria a volta. "portal com moldura de ouro" troca a moldura; "sem moldura" tira.
- "fechar esse portal" · "fechar todos os portais" · "mudar o destino desse portal para o end" · "lista de portais".

### 🏰 Estruturas
- **Do jogo:** "crie uma vila" (ou do deserto / da savana / da neve / da taiga), "templo do deserto", "templo da selva", "mansão", "cidade antiga", "fortaleza", "fortaleza do nether", "bastião", "cidade do end", "monumento", "câmaras de provação", "naufrágio", "iglu", "posto avançado", "portal em ruínas"...
- **Formas de qualquer bloco:** "esfera de vidro 10", "cúpula de vidro 15", "cubo de diamante 9", "pirâmide de ouro 20", "torre de pedra 30", "casa de madeira", "muro de pedra 40", "ponte 50", "castelo". Use "maciça" para encher por dentro.
- **Apagar:** "apague a vila", "destrua o templo", "apague a esfera", "apague a casa", "apague todas as estruturas". Nas estruturas do jogo, sai tudo o que foi construído (o terreno natural fica, e as ruas viram grama); as formas criadas pelo Infinito somem por inteiro.

### 🔮 Encantamentos em qualquer número
"encantar com afiação 1000", "encantar com proteção infinita", "encantar 1e100" (todos). Dizer o nome do encantamento no meio da frase põe **só ele**: "encante minha espada com afiação", "coloque afiação na minha espada", "put sharpness on my sword", "encanta mi espada con filo". O jogo guarda até 255; acima disso o mod aplica o efeito de verdade: afiação/julgamento/ruína dos artrópodes/poder dão dano extra, as proteções dão imunidade ao tipo de dano, repulsão arremessa longe, aspecto flamejante queima por muito tempo, pilhagem e fortuna multiplicam os drops, espinhos devolvem o dano, eficiência quebra tudo na hora e inquebrável vira indestrutível. A descrição do item mostra o nível real.

### 🧱 Reconstruir buracos
"reconstrua esses buracos" (ou "tape as crateras", "conserte o estrago das explosões", "fix the holes", "arregla los agujeros") conserta o que explosões destruíram em volta de você (raio de 40 blocos; "reconstrua os buracos 100" para mais):
- **Exato:** toda explosão (creeper, TNT...) é anotada antes de destruir. Cada bloco volta do jeito que era: chão, paredes, telhado. As anotações ficam salvas no mundo.
- **Buracos de antes** (de explosões que não foram anotadas): as crateras são tapadas até a borda, com o mesmo material dela, camada por camada (grama em cima, terra, pedra). Só buracos fechados, pequenos, secos e com borda de terreno natural: lago, rio, ravina e piscina construída não são tapados.

### 🌊 Catástrofes
- **Dilúvio:** "crie um dilúvio" (a água sobe num raio de 48 blocos, com tempestade). Você controla a área e a altura: "dilúvio 300" (raio de 300 blocos), "dilúvio raio 200 altura 40", "dilúvio gigante". Vai até 512 blocos de raio; os grandes sobem mais devagar para não travar. "secar" faz a água baixar.
- **Tsunami:** "crie um tsunami": uma onda 3D de verdade (com a água animada do jogo, crista de espuma e o tubo da onda), de **40 blocos de altura e 180 de largura** (o gigante: 80 × 360), avança devagar e pesada para onde você olha, arrasta tudo, quebra folhas, plantas e vidro e deixa uma inundação rasa que recua depois de 30 segundos. "tsunami gigante", "tsunami 300" (distância, padrão 250), "tsunami altura 120 largura 600" (até 256 × 1024), "parar o tsunami".
- **Chuva de raios:** "chuva de raios" ou "quero muitos raios": raios caem sem parar **onde você mira**, seguindo o cursor. "parar os raios" desliga.
- **Aura de raios:** "raios saindo do meu corpo" / "aura de raios": raios saem de você e acertam monstros e quem te atacar. "aura de raios em todos" acerta qualquer um por perto.

### ☄ Meteoros
- "crie um meteoro gigante": uma rocha 3D em brasa, girando, com cauda de fogo, cai do céu **onde você mirar**.
- **A mira:** o desejo abre a mira. No chão aparecem o anel da cratera (o raio de destruição, vermelho), o anel do fogo (amarelo), o tamanho do meteoro (branco) e uma coluna de luz no centro. **Roda do mouse:** o tamanho (a destruição acompanha); **Shift + roda:** só o raio de destruição; **Ctrl + roda:** até onde vai o fogo (na chuva: quantos meteoros). **Clique esquerdo** lança, **clique direito** cancela. "meteoro agora" cai direto onde você olha, sem mira.
- **Tamanho e destruição:** "meteoro tamanho 60" (até 200 blocos), "meteoro com raio de destruição 80" / "cratera 120" (até 200 blocos de raio). Os meteoros grandes caem de mais alto.
- Ao bater: explosão, cratera (com magma, basalto e obsidiana), o núcleo do meteoro enterrado no fundo (pedra-negra, magma, ferro bruto e às vezes detrito ancestral), onda de choque e um **incêndio que se espalha em anel por 200 blocos**.
- "meteoro 500" (área do fogo, até 1000), "meteoro tamanho 30", "meteoro de 30 blocos com área de 400", "chuva de meteoros 20" (a chuva também é mirada: cai em volta do ponto).
- O meteoro nasce longe e alto; os chunks por onde ele passa ficam ativos enquanto ele cai (antes, se ele nascesse longe dos jogadores, ficava parado no céu e caía depois, em outro lugar).
- A antiga chuva de TNT continua: "chuva de tnt" / "bombardeio".

### ⚫ Buraco negro
- "crie um buraco negro": ele nasce só com a sombra negra (o horizonte de eventos) e o espaço em volta já se dobra: a imagem atrás dele curva, gira e separa as cores (lente gravitacional, um efeito de tela).
- Conforme engole matéria, ganha o **disco de acreção** no estilo do Interstellar: fino, com anéis laranja e amarelos, mais quente perto do centro, girando mais rápido por dentro, com o arco do disco de trás por cima e por baixo da sombra e o anel de fótons na borda.
- A maré gravitacional **arranca blocos de todo o alcance** e eles voam para dentro; perto do horizonte, tudo some direto. Criaturas são esticadas (espaguetificação) e a sua câmera distorce.
- **Nada escapa:** dentro do alcance a gravidade arrasta mais rápido do que se consegue voar (até voando no criativo). Subsônico, supersônico, hipersônico, relativístico e **até a velocidade da luz ficam presos**: só foge quem for **mais rápido que a luz** (FTL para cima, veja *Velocidades*); da singularidade, só o imensurável. Isso vale até para você: fique invencível para não morrer lá dentro.
- **Horizonte de eventos:** 66576776 de dano por tick. **Singularidade:** dano infinito constante.
- "buraco negro 15" (horizonte, até 100), "buraco negro alcance 300", "aumentar o buraco negro", "apagar o buraco negro".
- **A mira:** o desejo abre a mira: a esfera do tamanho dele aparece onde você olha (fora do chão ou da parede em que você mirou; no céu, a uma distância boa), com o anel do alcance da gravidade (roxo). **Roda do mouse:** o tamanho; **Shift + roda:** o alcance. Se você estiver dentro do alcance, a tela avisa (ele vai te puxar). **Clique esquerdo** cria, **clique direito** cancela. "buraco negro agora" nasce direto na sua frente, longe o bastante para não te puxar e nunca enterrado.
- A lente só entorta a imagem quando o buraco negro está à vista: escondido atrás de um morro (ou dentro do chão) ela some, e na borda da tela ela não estica mais a imagem.

### ☀ Estrela e supernova
- "supernova": uma estrela enorme (64 blocos de raio) nasce no céu na sua frente, com a superfície fervendo e a coroa brilhando. Ela incha e avermelha (gigante vermelha), colapsa e **explode**: clarão na tela, tremor, uma bolha de luz se espalhando até 5× o tamanho da estrela, **2500 de dano** em quem ela pegar, tudo pegando fogo e o chão queimando em anel. No centro sobra um pulsar girando.
- "supernova 120" (raio da estrela, até 400), "supernova área 800", "supernova dano 9999".
- "crie uma estrela": só a estrela, brilhando. "exploda a estrela" faz a supernova depois. "apague a estrela".

### ✋ Telecinese
- "telecinese": o botão de atacar passa a **pegar** o que você olha (criatura, item ou até um bloco), que flutua na frente dos seus olhos e segue a sua mira com suavidade, balançando de leve, com contorno brilhante, runas entrando nele e um fio de energia saindo da sua mão.
- Clique de novo: **arremessa** (o que for atingido toma dano). Agachado + clique: solta devagar. Agachar segurando: puxa para mais perto.
- "levantar tudo com telecinese": tudo em volta sobe e gira em volta da sua mira; um clique arremessa tudo. "parar telecinese".

### 🚀 Velocidades (estilo wiki de powerscaling)
- "velocidade 1000" (m/s), "mach 10", "300 km/h", ou pelo nome da faixa: "supersônico", "hipersônico", "relativístico", "velocidade da luz", "FTL", "massivamente FTL", "10 vezes a luz", "velocidade infinita", "imensurável". "velocidade normal" volta ao normal.
- A tabela é a mesma do print (de Imóvel até Massivamente FTL+, mais Infinita e Imensurável), e a resposta mostra a faixa, Mach e % da luz.
- No mundo do jogo o movimento vai até 60 blocos por tick (o terreno não carrega mais rápido); para o resto (escapar de buraco negro) vale a velocidade de verdade.
- **Imensurável:** você não corre, você **se teleporta**: cada toque no W, A, S ou D é um salto instantâneo de 24 blocos para aquele lado (segurando, os saltos se repetem). Funciona **até com o tempo parado**, mesmo para quem não é Onipotente.

### ✧ Transcendência
Em vez de números (vida = 100, dano = 500), quem transcende ganha **estados e leis próprias**. O mod muda o próprio jogo (mixins em `getHealth()`, `isAlive()`, `isDeadOrDying()`, `hurt()`, `die()`, `tickEffects()`, `isPushable()`, `isPickable()`, fome...), mas **só para as criaturas marcadas**: o resto do jogo e os outros mods não são afetados. Tudo fica salvo no NBT da criatura e é enviado aos outros jogadores.
- **"transcender ataques"** (ou dano): cada golpe ensina. Um mesmo tipo de ataque, do mesmo tipo de atacante, faz 20% menos a cada vez; no 5º ele é **transcendido**: não faz mais efeito e **o dano volta para quem atacou**. Funciona com o dano de qualquer mod (vale o tipo de dano).
- **"transcender a vida"**: você **não morre**, mesmo sem invencibilidade. Sem tela de morte; com 0 corações você continua de pé.
- **Estados:** "me deixe indestrutível" (a vida é INDESTRUTÍVEL: `getHealth()` responde sempre cheia, nada fere) · "me deixe inclassificável" (a vida **não é um número**: `getHealth()` responde NaN, e nenhum mod que lê a vida entende o que você é) · "ser aniquilador" (todo golpe seu, ou do ser, é o **Infinito Absoluto**). A barra de vida vira o nome do estado.
- **Eventos:** "transcender eventos": ninguém mira, bate, interage, empurra ou acerta você.
- **Colisão e física:** "transcender colisão": intangível. Você atravessa paredes e interage com o mundo, mas nada te toca (nem projéteis, nem empurrão, nem a água).
- **Tempo:** "transcender o tempo": veneno, fogo, fome, ar, congelamento e efeitos não passam para você, e você anda com o tempo parado.
- **Dimensão:** "ir para a dimensão nativa": um lugar fora da realidade onde o tempo não passa e nada te afeta. Um **avatar** fica agindo no mundo real no seu lugar (o pedaço do mundo dele fica carregado); "sair da dimensão nativa" te manifesta onde ele estiver. A morte do avatar (ou do seu corpo) não te mata: você só se manifesta de novo.
- **Decretos:** regras gravadas na realidade, ligadas e desligadas na hora: "decretar dano = ignorado", "decretar fogo não me afeta", "decretar sem gravidade", "decretar efeitos ignorados", "decretar sem empurrão", "decretar ninguém me mira", "decretar dano refletido", "revogar decreto fogo", "revogar decretos".
- **Seres:** "crie um zumbi indestrutível e aniquilador", "crie 3 esqueletos inclassificáveis", "crie um ser intangível que transcendeu a vida com dano 50 e vida 500 tamanho 3". Sem criatura citada, nasce um "Ser" (um corpo).
- "transcender tudo", "transcendência" (mostra o estado); "desfazer a transcendência" desfaz tudo, "deixar de ser indestrutível" ou "parar de transcender o tempo" desfaz só aquilo. Vale para outros também: "transcender a vida desse zumbi".
- Quem transcende ganha partículas de luz e, na sua tela, a realidade ondula e se separa nas bordas.
- **Até onde o Minecraft deixa:** os "decretos" não reescrevem o código do jogo enquanto ele roda (o Java não permite mudar uma classe já carregada assim): os pontos de injeção são colocados quando o jogo abre, e cada decreto liga ou desliga a regra na hora. Eventos de outros mods que não podem ser cancelados ainda chegam a eles, mas tudo o que pode ser cancelado é cancelado antes de todos. E o tick do corpo não é pulado inteiro (isso quebraria andar, portais e o salvamento): só o que depende do tempo passar é congelado.
- O imortal (Onipotente + invencível) e quem transcendeu a vida não são apagados nem pelo Infinito Absoluto.

### 🌑 O fim
- "apague o planeta": o mundo normal vira vazio, bloco por bloco (inclusive o que ainda vai ser gerado). Quem renasce ganha uma plataforma. "restaure o planeta" faz ele nascer de novo, inteiro, da próxima vez que o mundo for aberto.
- "apague o mundo": contagem de 5 segundos, todos são desconectados e **a pasta do mundo é apagada do computador**. Não tem volta.
- Os dois pedem "confirmar". "cancelar" desiste (até durante a contagem).

### Imortalidade absoluta (blindada)
Com `invencível` ligado, **nada** te mata: dano, `/kill`, vazio, fome, afogamento, explosão... Sua vida fica sempre cheia.
Se você cair no vazio, é levado de volta para cima (se não houver chão, o mod cria uma plataforma de obsidiana).
Para desligar: `vulnerável` ou "não quero mais ser invencível".

Desde a 1.6 a imortalidade é **blindada por dentro do código do jogo** (mixins), contra outros mods que tentam matar "por fora do dano":
- **Remoção:** `discard()`, `remove()`, `setRemoved()` e `die()` não funcionam em você.
- **Vida:** `setHealth()` e a escrita direta em `DATA_HEALTH_ID` nunca deixam sua vida abaixo do máximo (nem com NaN).
- **Teleporte:** só vale o que é seu: os seus comandos (`/tp` que você digitou), portais e blocos em que você entra, pérola do End, fruta do coro, renascer, desmontar, acordar e os poderes do próprio mod. `/tp` de outro jogador, do console ou de command block, `teleportTo()` e mudanças de dimensão forçadas por outros mods não acontecem; `setPos()`/`moveTo()` silenciosos são desfeitos no tick seguinte.
- `diagnóstico` mostra se cada parte da blindagem está funcionando.

O que ainda pode te tirar do jogo (não é morte): ser kickado/banido, o servidor fechar, "apague o mundo", um crash, ou outro mod que também use mixin com prioridade maior que a nossa.

---

## Itens extras

### 🔱 Cetro da Onipotência
- **Clique direito**: usa o poder atual no ponto para onde você está olhando (até 128 blocos)
- **Shift + clique direito**: troca de poder
- **Tecla V** (com ele na mão): troca o jeito de mandar raios (e o poder passa a ser o Raio)

| Poder | O que faz |
|---|---|
| ⚡ Raio | Raios de verdade, de 4 jeitos (tecla V) |
| 💥 Explosão | Explosão mais forte que TNT |
| 🌀 Teletransporte | Te leva instantaneamente até onde você olha |
| ☀️ Julgamento Divino | Mata todos os monstros num raio de 48 blocos |
| 🐣 Gênesis | Cria 5 animais aleatórios |
| 🌙 Senhor do Tempo | Alterna entre dia e noite e limpa o clima |

**Receita:** bloco de diamante, estrela do Nether, bloco de diamante / vara de blaze no meio / vara de blaze no meio

**Os raios** são desenhados como raios reais: o canal é fractal (o zigue-zague de um raio de verdade) com ramos e ramos dos ramos; o líder desce do céu numa fração de segundo e depois o canal pisca de 2 a 4 vezes pelo mesmo caminho; o céu clareia a cada golpe e, perto, a tela pisca. O estalo é na hora, mas o **trovão anda na velocidade do som** (343 m/s): quanto mais longe, mais ele demora e mais grave chega. Os raios do céu fazem o que um raio do jogo faz (fogo, creeper carregado, porco que vira piglin zumbi, aldeão que vira bruxa) e mais o dano do cetro.

| Jeito (tecla V) | O que faz |
|---|---|
| ⚡ Relâmpago | Um raio enorme do céu exatamente onde você mira |
| 🌩 Tempestade | 14 raios caem em volta do ponto durante 2 segundos e meio |
| ⛓ Corrente | Sai do cetro, acerta a criatura mais perto da mira e salta de uma para outra (até 8) |
| 🔆 Descarga | Um arco contínuo do cetro até a mira por 1,5 s; segue a sua mira e queima o que estiver no caminho |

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
5. Quando ficar verde ✅, clique na execução e baixe **onipotencia-mod** em *Artifacts*. Dentro do zip está o `onipotencia-1.32.jar`.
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
  EstadoOnipotente.java     o que fica salvo no jogador (onipotente, voo, imortal, vida extra, alcance)
  Poderes.java              dano, vida, alcance e hitbox sem limite
  TempoParado.java          parar o tempo (congelamento, jogadores presos, dano guardado)
  Limites.java              tira o limite de 2048 do dano
  Alvos.java                descobre em quem o poder age (você, mob olhado, monstros, todos, jogador pelo nome)
  Maldicoes.java            remover a alma e o ar
  Comportamentos.java       mobs pacíficos, hostis ou neutros (um ou a espécie inteira)
  Corpos.java               clones, corpo poderoso e trocar de corpo (entity/Corpo.java é o clone)
  Controle.java             controlar mobs, clones e jogadores com o cursor
  Golpe.java                força do golpe e crateras ao clicar
  Portais.java              portais para qualquer lugar (block/PortalBlock.java é a superfície)
  Estruturas.java           estruturas do jogo e formas de qualquer bloco (criar e apagar)
  Encantos.java             encantamentos acima de 255 e seus efeitos
  Catastrofes.java          dilúvio, tsunami, chuva de raios no cursor e aura de raios
  Apocalipse.java           apagar o planeta e apagar o mundo
  Existencia.java           apagamento existencial (jogadores, espécies, blocos)
  Dimensoes.java            criar/destruir/reescrever dimensões e a 4ª dimensão
  MundoOnipotente.java      o que fica salvo no mundo (apagados, dimensões, regras)
  ModAttachments.java       salva esse estado (sobrevive à morte)
  ModItems.java             registro dos itens
  ModCreativeTabs.java      aba do criativo
  OnipotenciaEvents.java    imortalidade, vida extra, dano das armas, hitbox, poderes da Coroa
  client/TelaDesejo.java    a tela do Infinito (chat com respostas)
  client/ClientSetup.java   tecla I, ataque de longe, tela roxa do tempo parado, dano na descrição
  client/ClientHooks.java   recebe respostas, alcance e hitbox do servidor
  client/Interpretador.java acha itens/criaturas/efeitos/encantamentos pelo nome e divide vários pedidos
  network/                  pacotes entre cliente e servidor
  item/OmnipotenceItem.java a transformação
  item/InfinitoItem.java    abre a tela de desejos
  item/CetroItem.java       os 6 poderes do Cetro (Raios.java: os 4 jeitos de mandar raios; client/RaiosCliente.java: o desenho)
  Azathoth.java             Azathoth (a presença); AzathothControle.java: vagar, virar ele, devorar ao acaso e acordar
  FormaAzathoth.java        o corpo dele em números (espinha, patas, tentáculos, buraco negro), igual no servidor e no cliente
  entity/FilhoAzathoth.java o Filho de Azathoth (FilhoDeAzathoth.java: invocar e matar; client/DesenhoFilho.java: o desenho)
  RaioX.java                o raio X (client/XRay.java: ler e desenhar os minérios; mixin/cliente/LevelRendererMixin.java)
  Metamorfose.java          virar uma criatura (client/Metamorfoses.java: o desenho)
  client/DesenhoAzathoth.java  o desenho do corpo (carapaça, patas, olho do peito, tentáculos, buraco negro, rochas)
  entity/AzathothCoracao.java  o coração dele (a caixa de colisão pequena)
  Fim.java                  o ataque absoluto (marca na alma, sair do mundo sem remove(), não voltar, eras)
  Unico.java                só um Onipotente por mundo
  Reconstrucao.java         "reconstrua os buracos": anota as explosões e tapa crateras
  item/CoroaItem.java
  item/FrutoProibidoItem.java
src/main/resources/
  META-INF/neoforge.mods.toml        informações do mod
  assets/onipotencia/lang/           traduções (português, inglês e espanhol)
  assets/onipotencia/textures/item/  texturas 16x16
  data/onipotencia/recipe/           receitas
  data/onipotencia/dimension/        dimensões do mod (vazio, celestial, camadas W, vagas)
```
