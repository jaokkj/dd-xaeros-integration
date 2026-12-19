# Dungeon Difficulty Minimap HUD (`ddminimaphud`)

Mod de integração para **Minecraft 1.20.1 / Forge 47.x / Java 17** que mostra, junto ao minimapa do
Xaero, **uma única linha curta** no Info Display existente (`ddminimaphud_difficulty`) com a
dificuldade efetiva da área atual:

- dentro de uma dungeon/estrutura reconhecida pelo Dungeon Difficulty: o tipo de dificuldade do DD
  e o nível — por exemplo: `Dungeon — Nível 4`;
- em uma área cuja dificuldade válida tem escopo `BIOME`: o nome localizado do bioma e o nível — por
  exemplo: `Planície — Nível 4` (`pt_br`) / `Plains — Level 4` (`en_us`);
- sem dificuldade válida aplicável: estado vazio, limpando a linha.

A consulta é feita **no servidor lógico** (singleplayer: servidor integrado; multiplayer: servidor
dedicado) e sincronizada ao cliente por um pacote próprio do mod.

- **Autor:** wxsilv4
- **Licença:** [MIT](LICENSE) — Copyright (c) 2026 wxsilv4
- **Versão atual:** `1.1.0` (o JAR `1.0.0` anterior é preservado separadamente)

## Versões-alvo (fixadas)

| Componente | Versão | Observação |
|---|---|---|
| Minecraft | 1.20.1 | `mods.toml`: `[1.20.1,1.21)` |
| Forge | 47.x (compilado contra 47.2.0) | `mods.toml`: `[47,)` |
| Java | 17 | bytecode major 61 |
| Dungeon Difficulty | `3.8.0+1.20.1` (Forge) | obrigatório; `mods.toml`: `[3.8.0,3.9.0)` |
| Xaero's Minimap | `26.6.0` (Forge 1.20.1, `forge-1.20.1-26.6.0`) | opcional no cliente; integração validada apenas nessa versão |
| XaeroLib | `1.7.3` | vem embutido no JAR do Xaero's Minimap (JarJar); usado só como `compileOnly` |
| Xaero's World Map | — | não é necessário e não é suportado por este addon |

> As classes usadas do Dungeon Difficulty e do Xaero são **internas** (não há API pública estável
> nessas versões). Atualizações dos mods podem quebrar a integração; veja *Limitações*.

> **Protocolo de rede v2 (1.1.0):** o snapshot S → C ganhou o campo `biomeId` (identificador seguro
> do bioma; a tradução é resolvida no cliente). Cliente e servidor devem usar a mesma versão `1.1.0`
> do mod.

## Instalação

1. Use o JAR gerado em `build/libs/dd-xaeros-integration-1.1.0.jar` (não é necessário instalar
   fontes nem dependências de compilação). O JAR `dd-xaeros-integration-1.0.0.jar`, se presente em
   `build/libs`, não é sobrescrito.
2. Coloque o JAR na pasta `mods` da instância/clientes:
   - **Servidor dedicado:** instale o JAR 1.1.0 e o Dungeon Difficulty 3.8.0+1.20.1. O Xaero não é
     necessário no servidor.
   - **Clientes:** instale o JAR 1.1.0, o Dungeon Difficulty 3.8.0+1.20.1 e o Xaero's Minimap
     26.6.0. O Xaero's World Map é opcional e não é usado.
3. Pronto. A linha aparece no Info Display existente **"Dificuldade da área"** / **"Area Difficulty"**
   do Xaero (o mesmo `ddminimaphud_difficulty`; não há segunda linha nem display adicional). O
   jogador pode ligar/desligar, reordenar, alinhar e mudar cores na tela de Info Displays do Xaero.

Nenhum arquivo de configuração do Dungeon Difficulty, do Xaero ou do modpack é alterado pelo mod.

## Funcionamento

### Prioridade `STRUCTURE` sobre `BIOME` (confirmada no DD 3.8.0)

No Dungeon Difficulty `3.8.0+1.20.1`, `PatternMatching.getDifficultyResult(...)` percorre
`Config.Dimension` → `Config.Zone` e para na **primeira zona que casar** com dificuldade válida; não
existe prioridade global de estrutura sobre bioma. Por exemplo, no config padrão do End a zona de
bioma (`minecraft:the_end`) aparece antes das zonas de estrutura, então uma única chamada de
`getDifficultyResult(...)` poderia devolver `scope == BIOME` mesmo dentro de uma estrutura.

Para garantir a regra pedida (**estrutura sempre tem prioridade sobre bioma**), o servidor
(`DifficultySyncService`) faz:

1. **Verificação de estrutura primeiro:** percorre `config.dimensions` / `dimension.zones` na ordem
   do config do DD; para cada zona usa
   `LocationData.matches(zone.zone_matches, level)` e considera somente as que retornam
   `matches() == true` e `scope == STRUCTURE`. A dificuldade da zona é resolvida como no DD
   (`DifficultyTypes.resolved` + `Config.DifficultyReference` → `new Difficulty(type, level,
   entityLevel, rewardLevel)`) e só é aceita se `isValid()`. Os `dimension.zone_specifiers` são
   aplicados com `DifficultySearchResult.withType(...)` do mesmo modo que o DD. O primeiro resultado
   de estrutura válido é retornado.
2. **Fallback normal do DD:** se nenhuma zona de estrutura válida casar, chama
   `PatternMatching.getDifficultyResult(locationData, null, ScalingGoal.ENTITY, level)` e usa o
   resultado normalmente (bioma, dimensão ou fallback). Assim, ao sair da dungeon, uma zona de
   escopo `BIOME` volta a aparecer com o nome do bioma e o nível; sem resultado válido, envia o
   estado vazio e a linha é limpa. Escopos diferentes de `BIOME`/`STRUCTURE` (dimensão/fallback)
   preservam o comportamento anterior (rótulo do tipo de dificuldade do DD).

O config do DD é lido de `DungeonDifficulty.config.value` (campos públicos confirmados na versão
3.8.0). Como o tipo `ConfigManager` pertence ao `tiny-config`, que vem embutido no JAR do DD e não é
dependência declarada deste addon, o acesso ao campo é feito por reflexão leve (sem alterar
dependências do projeto); se o acesso falhar, o servidor usa apenas o fallback normal do DD.

### Servidor lógico (singleplayer: servidor integrado; multiplayer: servidor dedicado)

- `DifficultySyncService` consulta a posição do jogador a cada no máximo **10 ticks (0,5 s)** e
  imediatamente (no tick seguinte) em login, respawn e troca de dimensão.
- Consulta: `PatternMatching.LocationData.create(ServerLevel, player.blockPosition())` + verificação
  de estrutura prioritária + fallback `PatternMatching.getDifficultyResult(LocationData, null,
  ScalingGoal.ENTITY, ServerLevel)`.
- Snapshot enviado (`DifficultySyncPacket`):
  - `difficulty.type().name` e `difficulty.typeTranslationKey()`;
  - **`difficulty.level()`** (nível base; `entityLevel()` não é usado);
  - escopo (`DIMENSION`/`BIOME`/`STRUCTURE`), identificador da zona (`DifficultySearchResult.matchId()`),
    id da dimensão e, quando o escopo é `BIOME`, o **`biomeId`** (identificador de registro do bioma,
    ex.: `minecraft:plains`, obtido de `Match.matchingBiome()`); o servidor nunca envia texto
    localizado;
  - se não houver dificuldade válida, é enviado um **estado vazio** que limpa a linha no cliente.
- O pacote é enviado no login e depois **somente quando** algum campo do snapshot muda (tipo, nível,
  escopo, zona, dimensão ou bioma) — cobre mudança de bioma, entrada/saída de dungeon, troca de
  dimensão, tipo ou nível.
- O estado por jogador é limpo em logout e no desligamento do servidor.

### Cliente

- `ClientDifficultyState` monta e guarda em cache a `Component` da **única linha** lida pelo
  `XaeroInfoDisplayIntegration` no Info Display `ddminimaphud_difficulty`:
  - **escopo `STRUCTURE`** (e outros escopos que não `BIOME`): usa a tradução do tipo do Dungeon
    Difficulty (`difficulty.type.<código>`, via `Difficulty.typeTranslationKey()`) quando a chave
    existe no idioma do cliente (`I18n.exists`); caso contrário, usa um nome legível derivado de
    `difficulty.type().name` (`boss_dungeon` → `Boss Dungeon`). Ex.: `Dungeon — Nível 4`.
  - **escopo `BIOME`:** traduz o bioma com os dados de idioma do Minecraft usando a chave
    `biome.<namespace>.<path>` (ex.: `biome.minecraft.plains` → `Planície` em `pt_br`, `Plains` em
    `en_us`) via `I18n.exists`/`Component.translatable`; se a chave não existir (ex.: bioma de mod
    sem tradução), usa um fallback legível derivado apenas do path do identificador
    (`minecraft:soul_sand_valley` → `Soul Sand Valley`) — **nunca** mostra o identificador cru
    `namespace:path`. Ex.: `Planície — Nível 4`.
  - formato da linha: `%1$s — Nível %2$s` (`pt_br`) / `%1$s — Level %2$s` (`en_us`).
- A linha antiga e o estado vazio continuam iguais: snapshot inativo → `line = null` → o Info
  Display não adiciona linha. Não há notificações, toasts ou segunda linha.
- `XaeroInfoDisplayIntegration` e o identificador `ddminimaphud_difficulty` não foram alterados; se o
  Xaero não estiver instalado/for outra versão, a exibição continua sendo desativada com aviso no
  log, sem crash.

## APIs internas utilizadas

### Dungeon Difficulty `3.8.0+1.20.1` (`compileOnly`)

- `net.dungeon_difficulty.logic.PatternMatching`
  - `public static @Nullable DifficultySearchResult getDifficultyResult(LocationData, @Nullable ResourceLocation, ScalingGoal, ServerLevel)`
- `PatternMatching.LocationData`
  - `public static LocationData create(ServerLevel, BlockPos)`
  - `public boolean matches(Config.Dimension.Filters)` e
    `public Match matches(Config.Zone.Filters, @Nullable ServerLevel)`
- `PatternMatching.LocationData.Match`: `matches()`, `scope()`, `matchingBiome()`, `matchingStructure()`, `id()`
- `PatternMatching.DifficultySearchResult`: `difficulty()`, `locationData()`, `match()`, `matchId()`, `withType(String)`
- `net.dungeon_difficulty.logic.Difficulty`: `type()`, `level()`, `isValid()`, `typeTranslationKey()`; construtor público do record
- `net.dungeon_difficulty.logic.DifficultyTypes.resolved` (`public static List<Config.DifficultyType>`)
- `net.dungeon_difficulty.config.Config`: `dimensions[]`, `Dimension.world_matches/zones/zone_specifiers`,
  `Zone.zone_matches/difficulty`, `Zone.TypeOverride.zone_matches/difficulty_name`, `DifficultyReference` (name/level/entity_level/reward_level)
- `net.dungeon_difficulty.DungeonDifficulty.config` (campo público; `.value` público lido por reflexão por causa do `tiny-config` embutido)
- `net.minecraft.core.Holder.unwrapKey()`/`ResourceKey.location()` para o `biomeId`

### Minecraft/Forge 1.20.1

- Tradução de bioma no cliente: `net.minecraft.client.resources.language.I18n.exists(String)` e
  `Component.translatable(String)` com a chave `biome.<namespace>.<path>` (confirmada nos dados de
  idioma do Minecraft 1.20.1, ex.: `biome.minecraft.plains` → `Plains`/`Planície`).

### Xaero's Minimap `26.6.0` (`compileOnly`)

- `xaero.common.HudMod.INSTANCE` e `HudMod.getMinimap()`
- `xaero.hud.minimap.Minimap.getInfoDisplays()` → `xaero.hud.minimap.info.InfoDisplays.getManager()`
- `xaero.hud.minimap.info.InfoDisplayManager`: `add(InfoDisplay<?>)`, `get(String)`, `applyLocalConfig()`
- `xaero.hud.minimap.info.InfoDisplay` e `InfoDisplay.Builder`:
  `begin()`, `setId`, `setName`, `setDefaultState`, `setCodec(ConfigValueIOCodec)`, `setWidgetFactory`, `setCompiler`, `build`
- `xaero.hud.minimap.info.render.compile.InfoDisplayOnCompile<T>`:
  `onCompile(InfoDisplay<T>, InfoDisplayCompiler, MinimapSession, int, BlockPos)`
- `xaero.hud.minimap.info.render.compile.InfoDisplayCompiler.addLine(Component)`
- `xaero.hud.minimap.info.widget.InfoDisplayCommonWidgetFactories.OFF_ON`
- `xaero.lib.common.config.option.value.io.serialization.BuiltInConfigValueIOCodecs.BOOLEAN`

## Build

Requisitos: JDK 17 e acesso à internet (Maven do Forge/Minecraft e Maven do Modrinth).

```bat
gradlew.bat build
```

- O JAR final é gerado em `build/libs/dd-xaeros-integration-1.1.0.jar`.
- O JAR `dd-xaeros-integration-1.0.0.jar`, se presente em `build/libs`, é preservado (não use
  `clean` se quiser mantê-lo).
- O Gradle wrapper está incluído (`gradlew`, `gradlew.bat`, `gradle/wrapper`).
- O Dungeon Difficulty (`3.8.0+1.20.1-forge`) e o Xaero's Minimap (`forge-1.20.1-26.6.0`) são
  baixados do Maven do Modrinth (`https://api.modrinth.com/maven`) apenas como `compileOnly`.
- O `xaerolib-forge-1.20.1-1.7.3.jar` é extraído de `META-INF/jarjar/` do JAR do Xaero's Minimap
  para `build/xaerolib/`, usado apenas como `compileOnly`.
- Nenhum JAR de Minecraft, Forge, Dungeon Difficulty, Xaero's Minimap ou XaeroLib é incluído,
  sombreado, reempacotado ou redistribuído dentro do JAR do mod (o build não usa JarJar).

## Limitações

- **Prioridade e config do DD:** a verificação de estrutura primeiro usa os campos públicos do
  config do DD 3.8.0 (lidos via reflexão leve em `DungeonDifficulty.config.value`). Se o DD mudar
  esses campos ou o acesso falhar, o mod continua funcionando com o resultado normal de
  `getDifficultyResult(...)` (sem prioridade artificial). A ordem das zonas de estrutura e os
  `zone_specifiers` seguem o config do DD.
- **Escopos:** a linha usa nome de bioma apenas para `scope == BIOME`; `scope == STRUCTURE` usa o
  tipo de dificuldade do DD; dimensão/fallback mantêm o rótulo do tipo de dificuldade.
- **Tradução de bioma:** `biome.<namespace>.<path>` vem dos dados de idioma do Minecraft/resource
  packs; biomas de mods sem tradução usam o fallback legível do path, nunca o identificador cru.
- **Nível exibido:** é `difficulty.level()` (nível base). `entityLevel()` e `rewardLevel()` não são
  exibidos. O multiplicador de `per_player_difficulty` não faz parte do resultado de
  `PatternMatching` e não é mostrado.
- **Consulta de área:** regras específicas de entidade (ex.: `wither`, `ender_dragon`) não entram no
  resultado de área porque a consulta usa `sourceId == null`. Estruturas são detectadas pelo
  `StructureManager` do chunk + bounding box do `StructureStart` (mesma lógica do DD). O
  identificador da zona (`zoneId`) usa `DifficultySearchResult.matchId()` e não é usado como nome
  de instância.
- **Atualização:** mudanças de bioma, dungeon, dimensão, tipo ou nível aparecem em até ~0,5 s
  (intervalo de 10 ticks); login, respawn e troca de dimensão são sincronizados no tick seguinte.
- **Rede:** cliente e servidor precisam usar a mesma versão (`1.1.0`, protocolo v2) por causa do
  novo campo `biomeId`.
- **APIs internas e não documentadas:** o Dungeon Difficulty 3.8.0 não expõe API pública estável e
  o Xaero's Minimap 26.6.0 não tem pacote `api`; o código está fixado nessas versões.
- **Avisos do DD:** o Dungeon Difficulty mantém seus próprios títulos/subtítulos de anúncio quando
  `announcement.enabled` está ativo no config dele; este mod não os altera nem os substitui.
- **Posição/aparência:** a linha fica no Info Display existente do Xaero; posição exata, alinhamento,
  cores e visibilidade seguem as configurações de Info Displays do Xaero. Não há segunda linha,
  notificações ou toasts.
- **Status de verificação:** o projeto foi compilado com sucesso (`BUILD SUCCESSFUL`) e o JAR foi
  inspecionado; **não foi executado dentro do Minecraft** nesta etapa. A prioridade
  `STRUCTURE`/`BIOME`, a tradução dos biomas e a atualização em jogo devem ser validadas em jogo.
