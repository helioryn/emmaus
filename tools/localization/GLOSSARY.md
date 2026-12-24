# Translation glossary and tone guide (first wave)

Used for the AI-drafted first-wave tables in `localization/es.json`,
`localization/pt-BR.json`, `localization/fr.json` and `localization/de.json`
(T-20261221-124). The drafts cover every key in `localization/en.json` and are
**pending native-speaker review** before shipping — each locale file carries
that status in its top-level `note`.

## Tone

- Warm, plain and pastoral: say "you" the way a kind teacher would, avoid
  jargon, churchy stiffness or marketing language.
- Short UI labels stay short (especially uppercase eyebrows/card labels such as
  `home_start_here`, `home_continue_reading`, `home_guided_path`,
  `home_next_mark`, `mark_card_label`, `milestone_celebration_new_mark`).
- Prefer natural verbs for actions ("Añadir", "Adicionar", "Ajouter",
  "Hinzufügen") and imperative forms for prompts on buttons.
- Keep sentence punctuation light; use language-appropriate quotes
  («…», “…”, „…“) around UI names and references.

## Non-negotiables (checked by the exporter and tests)

- Never translate Scripture text; Bible translations are separate licensed
  content. Guided-path stop titles are short thematic labels, not verse text.
- Never change `{placeholders}`, argument names/types or plural shapes.
- `app_name` stays `Emmaus`. Translation codes/names (KJV, BSB, WLC, YTC,
  STEPBible, etc.), licence names (`PolyForm Noncommercial License 1.0.0`),
  the YTC attribution and URLs stay verbatim (`settings_about_body`,
  `settings_about_licence`).
- The long accessibility notes (`desktop_settings_shortcuts_note`,
  `journey_scene_a11y_*`) keep the same factual content; do not drop keys or
  claims.

## Core glossary

| English | Español (es) | Português (BR) | Français (fr) | Deutsch (de) |
|---|---|---|---|---|
| Scripture(s) | Escritura(s) | Escritura(s) | Écriture(s) | Schrift |
| the Word | la Palabra | a Palavra | la Parole | das Wort |
| Lord | Señor | Senhor | Seigneur | Herr |
| God | Dios | Deus | Dieu | Gott |
| Holy Spirit | Espíritu Santo | Espíritu Santo | Saint-Esprit | Heiliger Geist |
| Gospel(s) | Evangelio(s) | Evangelho(s) | Évangile(s) | Evangelium/Evangelien |
| Old/New Testament | Antiguo/Nuevo Testamento | Antigo/Novo Testamento | Ancien/Nouveau Testament | Altes/Neues Testament |
| repentance | arrepentimiento | arrependimento | repentance | Buße |
| salvation | salvación | salvação | salut | Heil |
| verse / chapter / book | versículo / capítulo / libro | versículo / capítulo / livro | verset / chapitre / livre | Vers / Kapitel / Buch |
| passage | pasaje | trecho | passage | Abschnitt |
| translation (Bible version) | traducción | tradução | traduction | Übersetzung |
| cross-reference | referencia cruzada | referência cruzada | référence croisée | Querverweis |
| commentary | comentario | comentário | commentaire | Kommentar |
| interlinear | interlineal | interlinear | interlinéaire | Interlinear |
| Strong's number | número de Strong | número de Strong | numéro Strong | Strong-Nummer |
| morphology | morfología | morfologia | morphologie | Morphologie |
| lexicon | léxico | léxico | lexique | Lexikon |
| concordance | concordancia | concordância | concordance | Konkordanz |
| note / notebook | nota / cuaderno | nota / caderno | note / carnet | Notiz / Notizbuch |
| highlight | resaltado | destaque | surlignage | Markierung |
| bookmark | marcador | marcador | marque-page | Lesezeichen |
| tag | etiqueta | etiqueta | étiquette | Tag |
| reading plan | plan de lectura | plano de leitura | plan de lecture | Lesplan |
| streak | racha | sequência | série | Serie |
| pack(s) | paquete(s) | pacote(s) | pack(s) | Paket(e) |
| sermon | sermón | sermão | sermon | Predigt |
| outline | esquema | esboço | plan | Gliederung |
| application | aplicación | aplicação | application | Anwendung |
| thread (Follow) | hilo | fio | fil | Faden |
| guided path | camino guiado | caminho guiado | parcours guidé | geführter Weg |
| stop | parada | parada | étape | Station |
| journey | camino (Jornada en Android) | jornada | chemin | Weg |
| mark / milestone | marca / hito | marca | marque | Marke |
| garden path | sendero del jardín | caminho do jardim | sentier du jardin | Gartenweg |
| lantern | farol | lanterna | lanterne | Laterne |
| dictionary | diccionario | dicionário | dictionnaire | Wörterbuch |
| topics | temas | tópicos | thèmes | Themen |
| library | biblioteca | biblioteca | bibliothèque | Bibliothek |
| Settings | Ajustes | Configurações | Réglages | Einstellungen |
| Home | Inicio | Início | Accueil | Start |
| Read | Leer | Ler | Lire | Lesen |
| Search | Buscar | Buscar | Rechercher | Suchen |
| Notes | Notas | Notas | Notes | Notizen |
| Follow | Seguir | Seguir | Suivre | Folgen |
| Word study | Estudio de palabras | Estudo de palavras | Étude du mot | Wortstudium |
| Parsing search | Búsqueda de análisis | Busca de análise | Recherche d'analyse | Parsing-Suche |
| Support | Apoyar | Apoiar | Soutenir | Unterstützen |
| (the) study desk/panel | escritorio/panel de estudio | mesa/painel de estudo | bureau/panneau d'étude | Studientisch/Studienbereich |

## Native review checklist

1. Read the locale file's `note`; keep the "pending native review" wording
   until review is complete.
2. Check the glossary table first and apply any term change across all keys in
   that locale (a term should not flip within a screen).
3. Skim the uppercase/short labels in place (Home card eyebrows, mark card and
   milestone celebration labels) for clipping — they are fixed-width on some
   surfaces.
4. Check the long notes: `desktop_settings_shortcuts_note`,
   `desktop_tour_make_body`, `settings_about_body` (names/URLs verbatim),
   `journey_scene_a11y_*`, `reader_verse_desc*`.
5. Run `python3 tools/localization/export_strings.py --check` plus the strict
   `--platform android --check --locale <x>` checks; run the desktop tests.
   Update `README.md` status to "reviewed by <name>, <date>" only after review.
