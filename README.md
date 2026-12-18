# Dungeon Difficulty Minimap HUD (`ddminimaphud`)

Mod de integração para **Minecraft 1.20.1 / Forge 47.x / Java 17** que mostra, junto ao minimapa do
Xaero, uma linha curta com o **tipo** e o **nível base** da dificuldade efetiva da área atual — por
exemplo: `Dungeon — nível 4`.

A consulta é feita **no servidor lógico** usando o resultado de área do **Dungeon Difficulty 3.8.0**,
e o resultado é sincronizado ao cliente por um pacote próprio somente quando muda.

## Autor e licença

- **Autor:** wxsilv4
- **Licença:** [MIT](LICENSE)

## Versões-alvo (fixadas)

| Componente | Versão | Observação |
|---|---|---|
| Minecraft | 1.20.1 | `mods.toml`: `[1.20.1,1.21)` |
| Forge | 47.x (compilado contra 47.2.0) | `mods.toml`: `[47,)` |
| Java | 17 | bytecode major 61 |
| Dungeon Difficulty | `3.8.0+1.20.1` (Forge) | obrigatório; `mods.toml`: `[3.8.0,3.9.0)` |
| Xaero's Minimap | `26.6.0` (Forge 1.20.1, `forge-1.20.1-26.6.0`) | opcional no cliente; integração validada apenas nessa versão |
| XaeroLib | `1.7.3` | vem embutido no JAR do Xaero's Minimap (JarJar); usado só como `compileOnly` |
| Xaero's World Map | — | não é necessário e não é suportado nesta versão |

> As classes usadas do Dungeon Difficulty e do Xaero são **internas** (não há API pública estável
> nessas versões). Atualizações dos mods podem quebrar a integração; veja *Limitações*.

## Instalação

1. Use o JAR gerado em `build/libs/dd-xaeros-integration-1.0.0.jar` (não é necessário instalar fontes nem
   dependências de compilação).
2. Coloque o JAR na pasta `mods` da instância/clientes:
   - **Servidor dedicado:** instale o JAR e o Dungeon Difficulty 3.8.0+1.20.1. O Xaero não é
     necessário no servidor.
   - **Clientes:** instale o JAR, o Dungeon Difficulty 3.8.0+1.20.1 e o Xaero's Minimap 26.6.0.
     O Xaero's World Map é opcional e não é usado.
3. Pronto. No cliente, a linha aparece no sistema de **Info Displays** do Xaero, junto ao minimapa
   (abaixo quando o minimapa está na metade superior da tela; acima quando está na metade inferior).
   O jogador pode ligar/desligar, reordenar, alinhar e mudar as cores na tela de configurações de
   Info Displays do Xaero; o display se chama **"Dificuldade da área"** (`pt_br`) /
   **"Area Difficulty"** (`en_us`).

Nenhum arquivo de configuração do Dungeon Difficulty, do Xaero ou do modpack é alterado pelo mod.

## Funcionamento

### Servidor lógico (singleplayer: servidor integrado; multiplayer: servidor dedicado)

- `DifficultySyncService` consulta, para cada jogador, a posição do jogador com:
  - `PatternMatching.LocationData.create(ServerLevel, player.blockPosition())`
  - `PatternMatching.getDifficultyResult(locationData, null, ScalingGoal.ENTITY, ServerLevel)`
    (consulta de área: `sourceId == null`, a mesma usada pelo Dungeon Difficulty para escalar mobs).
- Do resultado válido (`Difficulty.isValid()`), o snapshot enviado contém:
  - `difficulty.type().name` e `difficulty.typeTranslationKey()`;
  - **`difficulty.level()`** — o nível base da zona/dimensão (não é usado `entityLevel()`);
  - escopo (`DIMENSION`, `BIOME` ou `STRUCTURE`), identificador da zona (`DifficultySearchResult.matchId()`)
    e id da dimensão.
- Se não houver dificuldade válida (jogador fora de zona/dimensão com dificuldade), é montado um
  **estado vazio** que limpa a linha no cliente.
- A consulta ocorre no máximo a cada **10 ticks (0,5 s) por jogador**. Login, respawn e troca de
  dimensão disparam sincronização imediata (no tick seguinte).
- Um pacote S → C próprio (`ddminimaphud:main`, `DifficultySyncPacket`) é enviado no login e depois
  **somente quando** tipo, nível, escopo, identificador da zona ou dimensão mudam (o `equals` do
  record `DifficultySnapshot` cobre todos esses campos, inclusive o estado vazio).
- O estado por jogador é limpo em logout e no desligamento do servidor.

### Cliente

- `ClientPacketHandler` recebe o snapshot na thread do cliente e `ClientDifficultyState` monta e
  mantém em cache a `Component` da linha:
  - usa a tradução do tipo do Dungeon Difficulty (`difficulty.type.<código>`) quando a chave existe
    no idioma do cliente (`I18n.exists`);
  - caso contrário, usa um nome legível derivado de `difficulty.type().name` (ex.: `boss_dungeon` →
    `Boss Dungeon`).
  - formato traduzido: `%1$s — nível %2$s` (`pt_br`) / `%1$s — level %2$s` (`en_us`).
- `XaeroInfoDisplayIntegration` registra **um** `InfoDisplay<Boolean>` no Xaero's Minimap
  (`id = "ddminimaphud_difficulty"`):
  - executado somente no lado cliente (`FMLEnvironment.dist == Dist.CLIENT`), a partir do tick do
    cliente, quando o Xaero já terminou de carregar;
  - idempotente: se o id já existir no `InfoDisplayManager`, não registra de novo;
  - se o Xaero não estiver instalado, se a versão não for exatamente `26.6.0` ou se ocorrer qualquer
    erro de linkagem/registro, apenas essa exibição é desativada (log único) e o mod continua
    rodando sem crash;
  - o callback `onCompile` apenas lê a linha em cache e chama `compiler.addLine(Component)`, exibindo
    uma única linha curta.
- Não há notificações, toasts, action bar, mapa de calor, waypoints, HUD alternativo nem integração
  com o Xaero's World Map.

## APIs internas utilizadas

### Dungeon Difficulty `3.8.0+1.20.1` (`compileOnly`)

- `net.dungeon_difficulty.logic.PatternMatching`
  - `public static @Nullable DifficultySearchResult getDifficultyResult(LocationData, @Nullable ResourceLocation, ScalingGoal, ServerLevel)`
- `PatternMatching.LocationData` (record)
  - `public static LocationData create(ServerLevel, BlockPos)`
- `PatternMatching.DifficultySearchResult` (record)
  - `difficulty()`, `locationData()`, `match()`, `matchId()`
- `PatternMatching.LocationData.Match` → `scope()` (`DIMENSION`/`BIOME`/`STRUCTURE`), `matchingBiome()`, `matchingStructure()`
- `net.dungeon_difficulty.logic.Difficulty` (record)
  - `type()` (`Config.DifficultyType.name`), `level()`, `isValid()`, `typeTranslationKey()`
- `net.dungeon_difficulty.logic.ScalingGoal.ENTITY`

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

- O JAR final é gerado em `build/libs/dd-xaeros-integration-1.0.0.jar`.
- O Gradle wrapper está incluído (`gradlew`, `gradlew.bat`, `gradle/wrapper`).
- O Dungeon Difficulty (`3.8.0+1.20.1-forge`) e o Xaero's Minimap (`forge-1.20.1-26.6.0`) são
  baixados do Maven do Modrinth (`https://api.modrinth.com/maven`) apenas como `compileOnly`.
- O `xaerolib-forge-1.20.1-1.7.3.jar` não é publicado separadamente para 1.20.1; a tarefa Gradle
  `extractXaeroLib` extrai uma cópia de `META-INF/jarjar/` do próprio JAR do Xaero's Minimap para
  `build/xaerolib/`, usada apenas como `compileOnly`.
- Nenhum JAR de Minecraft, Forge, Dungeon Difficulty, Xaero's Minimap ou XaeroLib é incluído,
  sombreado, reempacotado ou redistribuído dentro do JAR do mod (o build não usa JarJar).

## Limitações

- **APIs internas:** o Dungeon Difficulty 3.8.0 não expõe API pública documentada; o Xaero's Minimap
  26.6.0 não tem pacote `api` (o sistema `xaero.hud.minimap.info.InfoDisplay` é interno e já mudou de
  pacote em versões anteriores). O código está fixado nessas versões; mudanças futuras podem exigir
  atualização do mod.
- **Versão do Xaero:** se outra versão do Xaero's Minimap estiver instalada, a linha é desativada
  automaticamente (sem crash) em vez de tentar usar classes potencialmente incompatíveis.
- **Sem fallback visual:** sem Xaero (ou com integração desativada), o mod continua funcionando
  (consulta/sincronização), mas nenhuma linha é exibida. Não há HUD alternativo nesta versão.
- **Nível exibido:** é `difficulty.level()` (nível base). `entityLevel()` e `rewardLevel()` não são
  exibidos. O multiplicador de `per_player_difficulty` não faz parte do resultado de
  `PatternMatching` e não é mostrado.
- **Consulta de área:** regras específicas de entidade (ex.: `wither`, `ender_dragon`) não entram no
  resultado de área porque a consulta usa `sourceId == null`. Estruturas são detectadas pelo
  `StructureManager` do chunk + bounding box do `StructureStart` (mesma lógica do DD).
- **Identificador da zona:** usa `DifficultySearchResult.matchId()`, que prioriza o bioma caso a zona
  combine filtros de bioma e estrutura (comportamento do próprio DD). O escopo também é enviado, então
  mudanças de escopo ainda geram atualização.
- **Atualização:** mudanças de dificuldade dentro da mesma área aparecem em até ~0,5 s (intervalo de
  10 ticks). Login, respawn e troca de dimensão são sincronizados no tick seguinte ao evento.
- **Avisos do DD:** o Dungeon Difficulty mantém seus próprios títulos/subtítulos de anúncio quando
  `announcement.enabled` está ativo no config dele; este mod não os altera nem os substitui.
- **Posição/aparência:** a linha fica no Info Display do Xaero; posição exata (abaixo/acima do
  minimapa), alinhamento, cores e visibilidade seguem as configurações de Info Displays do Xaero.
- **Sem testes automatizados:** esta versão não inclui testes.
