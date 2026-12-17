"""Builds the user guide (English and French) from the function pack: src/main/webapp/www/help/user-guide[-fr].html."""
import html
import json
import os

HERE = os.path.dirname(os.path.abspath(__file__))
_UP = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
# tools/ sits in the module folder (working copy) or next to it (repository: ebx-ai-functions/ and tools/)
ROOT = _UP if os.path.isdir(os.path.join(_UP, "src")) else os.path.join(_UP, "ebx-ai-functions")
MODULE_ROOT = ROOT
PACK = os.path.join(ROOT, "src/main/resources/com/on/ebx/aifunctions/pack/pack-v1.json")
OUT = os.path.join(ROOT, "src/main/webapp/www/help")

CAT = {"en": {"STANDARDIZATION": "Standardize", "VALIDATION": "Validate", "ENRICHMENT": "Enrich", "CLASSIFICATION": "Classify",
              "EXTRACTION": "Extract", "GENERATION": "Write", "TRANSLATION": "Translate", "QUALITY": "Data quality", "MATCHING": "Match"},
       "fr": {"STANDARDIZATION": "Normaliser", "VALIDATION": "Valider", "ENRICHMENT": "Enrichir", "CLASSIFICATION": "Classer",
              "EXTRACTION": "Extraire", "GENERATION": "Rédiger", "TRANSLATION": "Traduire", "QUALITY": "Qualité des données", "MATCHING": "Rapprocher"}}
ORDER = ["STANDARDIZATION", "VALIDATION", "ENRICHMENT", "CLASSIFICATION", "EXTRACTION", "GENERATION", "TRANSLATION", "QUALITY", "MATCHING"]

STYLE = """
body{font:15px/1.55 -apple-system,'Segoe UI',Lato,Arial,sans-serif;color:#1b1b2f;margin:0;background:#fff}
main{max-width:980px;margin:0 auto;padding:28px 32px 60px}
h1{font-size:28px;margin:0 0 4px;color:#14113a}h2{font-size:20px;margin:34px 0 10px;color:#14113a;border-bottom:2px solid #efe4ff;padding-bottom:6px}
h3{font-size:16px;margin:20px 0 6px}p.lead{color:#555;font-size:16px;margin:0 0 18px}
.cards{display:grid;grid-template-columns:repeat(auto-fill,minmax(270px,1fr));gap:12px;margin:14px 0}
.card{border:1px solid #e4e2ef;border-radius:12px;padding:14px 16px;background:#fbfaff}.card b{display:block;margin-bottom:4px;color:#7F17FF}
ol li,ul li{margin:4px 0}table{border-collapse:collapse;width:100%;font-size:14px;margin:8px 0}
th,td{border-bottom:1px solid #eceaf3;padding:7px 8px;text-align:left;vertical-align:top}th{background:#f6f3ff;font-weight:600}
td.n{color:#7F17FF;font-weight:600;width:34px}.tag{display:inline-block;background:#efe4ff;color:#5a10b8;border-radius:10px;padding:1px 9px;font-size:12px;font-weight:600}
.note{background:#f3fbf7;border-left:4px solid #1f9d6b;padding:10px 14px;border-radius:6px;margin:12px 0}
.warn{background:#fff8ec;border-left:4px solid #d9901a;padding:10px 14px;border-radius:6px;margin:12px 0}
nav a{color:#7F17FF;text-decoration:none;margin-right:14px;font-size:14px}code{background:#f3f1f8;padding:1px 5px;border-radius:4px;font-size:13px}
"""

T = {
"en": dict(
 lang="en", title="AI functions — user guide",
 lead="Ready-made AI functions for the EBX AI Assistant: test them, add them to any of your tables, and let business users review the AI's suggestions on each record.",
 nav=["What it is", "Who can do what", "Find a function", "Test a function", "Use it on a table", "On a record", "The functions", "For administrators"],
 what_h="What it is",
 what=["<b>A library of AI functions.</b> Each function tells the AI what to read on a record, what to fill in, and how. Examples: standardize an address, check an IBAN, classify a product, summarize a text.",
       "<b>Tested before use.</b> Every function comes with example values and the answer expected. One click runs them on the AI models of your EBX and shows which answers are right.",
       "<b>Added to your tables in three steps.</b> Choose the table, check the fields, install. The function then appears in the record's <i>Actions › AI Assistant</i>, where the user reviews each suggestion before saving.",
       "<b>Nothing is saved without a person.</b> The AI only suggests. Explanations (sources, confidence) are shown and never saved."],
 who_h="Who can do what",
 who_rows=[("Administrator", "Everything, including installing functions on data models that are files of a module (for example the FastTrack models) and removing AI Functions from the server."),
           ("Data Steward", "Changes functions, tests them, adds them to tables built in EBX (Data Model Assistant)."),
           ("Business User, Requester", "Browse and test the functions, try them on the demo records, see how a function would be used on a table."),],
 who_note="Everything follows the EBX permissions of each user: a user only sees and changes what EBX allows.",
 find_h="Find a function",
 find=["Open the <b>AI Functions</b> perspective. Its first page, <b>AI functions</b>, shows every function as a card, grouped: Standardize, Validate, Enrich, Classify, Extract, Write, Translate, Data quality.",
       "Type what the AI should do in the search box (\"address\", \"LEI\", \"translate\"), or use the filters on the left.",
       "The tiles at the top count the functions active in an AI Assistant, those whose tests all passed, those never tested, and those to improve.",
       "Each card shows what the function does, its tests, its best pass rate and the tables it is used on, with <b>Open</b>, <b>Test</b> and <b>Use on a table</b>."],
 test_h="Test a function",
 test=["On a card, click <b>Test</b> (or open the function and click <b>Test the function</b>).",
       "Click one of the <b>Test with …</b> buttons: the library's default test model first (GPT-6.1 Terra), then each AI model of EBX's AI Assistant administration that OpenAI still serves.",
       "The tests run four at a time; each shows its example values and turns Passed or Failed. Failed tests come first, with the AI's answer and what was expected.",
       "Earlier runs stay on the left: compare models (for example GPT-6.1 Terra, fast and low cost, against GPT-6.2 Sol, more thorough).",
       "<b>Try it with your own values</b>: type values as they would be on a record and click <b>Ask the AI</b>; nothing is saved. Data Stewards and administrators can keep the answer as a new test (<b>Save as a test</b>), or write one themselves. <b>Add more tests</b> opens it; <b>Review the tests</b> lists the function's tests."],
 use_h="Use it on a table",
 use=["Click <b>Use on a table</b>.",
      "<b>1. Choose the table</b>: dataspace, dataset and table from the lists, and the AI model (the one with the best test results is proposed).",
      "<b>2. Choose the fields</b>: the function is generic, so its inputs and outputs are matched with the table's fields by name; change any that is not right. Optional ones can be left on <i>Not used on this table</i>: the AI is then not asked about them. Some functions also have a setting for the table (for example the language to translate into).",
      "<b>3. Review and install</b>: a picture shows what the AI reads, what it is asked and what it suggests. Click <b>Install</b>.",
      "Or click <b>Download a package for the data model administrator</b>, when the data model must not be changed from this screen (SaaS, a read-only module, a change process): nothing is changed on the server. For a Data Model Assistant model, the package is the model's own export with the function added to its AI Assistant file: the administrator imports it (data model <i>Actions › Import data model › From a local document</i>) and publishes. For a model in a module, the package holds the XSD and its files with the AI Assistant file updated, and a README saying where it goes."],
 use_note="<b>Tables built in EBX</b> (Data Model Assistant): the function is active at once. <b>Tables of a module</b> (files on the server, for example the FastTrack models): only an administrator installs; in development mode the data model is reloaded at once, otherwise at the next restart of EBX. A copy of the previous file is always kept.",
 rec_h="On a record",
 rec=["Open a record of the table, then <b>Actions › AI Assistant</b>.",
      "Choose the function's tab and click <b>Execute</b>: the suggestions appear in yellow, with the AI's explanations below.",
      "Keep, change or revert each suggestion, then <b>Save</b>. Nothing is written until you save.",
      "A function runs only when the fields it requires are filled in on the record."],
 rec_note="Try it on the demo data first: the perspective's <b>Try on demo data</b> section has Organizations, Items, Persons and Notes with the functions already installed.",
 fn_h="The functions", fn_cols=["#", "Function", "What it does"],
 adm_h="For administrators",
 adm=["<b>Installation</b>: copy <code>ebx-ai-functions.war</code> into Tomcat's <code>webapps</code>. At startup the module creates the AI Functions dataspace, the library, the demo data, the forms and explorer (when the Layout Designer is installed), the perspective, and opens the dataspace to the perspective's profiles. No other step.",
      "<b>AI key for the tests</b>: the tests call OpenAI with the key in the file named in the library's Settings (by default <code>openai-license.txt</code> in the EBX home). The key is never stored in EBX.",
      "<b>Who may change the library</b>: administrators and Data Stewards. Other roles: <code>-Debx.aifunctions.editors=Steward,OtherRole</code>.",
      "<b>Turning parts off</b>: <code>-Debx.aifunctions.perspective=false</code> (no perspective), <code>-Debx.aifunctions.grantDataspace=false</code> (no dataspace permissions).",
      "<b>Every change to a data model file</b> is logged in <code>&lt;EBX home&gt;/ai-functions/changes.log</code>, with a copy of the file before the change in <code>ai-functions/backups</code>.",
      "<b>Log</b>: the module writes what it sets up and what it changes in <code>&lt;EBX home&gt;/ai-functions/ai-functions.log</code> and in EBX's <code>kernel.log</code> (lines starting with <code>[ai-functions]</code>).",
      "<b>AI models</b>: the functions use the models of <i>Administration › AI Assistants administration</i>. When OpenAI retires a model (GPT-5 and GPT-5 mini in December 2026), choose a current one there; a model EBX does not list is entered with <i>LLM type › [custom]</i>, then Save, then <i>LLM custom type</i>.",
      "<b>Uninstall</b>, two steps: open <b>Settings › Remove from this server</b> (administrators) and click <b>Remove AI Functions from this server</b>; it removes the AI Functions dataspace, the perspective, the module's forms and explorer and its access rows. Then delete <code>ebx-ai-functions.war</code> from Tomcat's <code>webapps</code>. Functions already installed on your tables stay and keep working."],
),
"fr": dict(
 lang="fr", title="Fonctions IA — guide de l'utilisateur",
 lead="Des fonctions IA prêtes à l'emploi pour l'assistant IA d'EBX : testez-les, ajoutez-les à vos tables, et laissez les utilisateurs métier vérifier les suggestions de l'IA sur chaque enregistrement.",
 nav=["Présentation", "Qui peut faire quoi", "Trouver une fonction", "Tester une fonction", "L'utiliser sur une table", "Sur un enregistrement", "Les fonctions", "Pour les administrateurs"],
 what_h="Présentation",
 what=["<b>Une bibliothèque de fonctions IA.</b> Chaque fonction dit à l'IA ce qu'elle lit sur un enregistrement, ce qu'elle remplit, et comment. Exemples : normaliser une adresse, vérifier un IBAN, classer un produit, résumer un texte.",
       "<b>Testées avant usage.</b> Chaque fonction a des valeurs d'exemple et la réponse attendue. Un clic les lance sur les modèles d'IA de votre EBX et montre les réponses justes.",
       "<b>Ajoutées à vos tables en trois étapes.</b> Choisir la table, vérifier les champs, installer. La fonction apparaît alors dans <i>Actions › Assistant IA</i> de l'enregistrement, où l'utilisateur vérifie chaque suggestion avant d'enregistrer.",
       "<b>Rien n'est enregistré sans une personne.</b> L'IA ne fait que suggérer. Les explications (sources, confiance) sont affichées et jamais enregistrées."],
 who_h="Qui peut faire quoi",
 who_rows=[("Administrateur", "Tout, y compris installer des fonctions sur les modèles de données qui sont des fichiers d'un module (par exemple les modèles FastTrack) et retirer AI Functions du serveur."),
           ("Data Steward", "Modifie les fonctions, les teste, les ajoute aux tables construites dans EBX (Data Model Assistant)."),
           ("Utilisateur métier, Demandeur", "Consulte et teste les fonctions, les essaie sur les données de démonstration, voit comment une fonction serait utilisée sur une table."),],
 who_note="Tout suit les permissions EBX de chaque utilisateur : il ne voit et ne modifie que ce qu'EBX autorise.",
 find_h="Trouver une fonction",
 find=["Ouvrez la perspective <b>AI Functions</b>. Sa première page, <b>Fonctions IA</b>, montre chaque fonction sous forme de carte, par groupe : Normaliser, Valider, Enrichir, Classer, Extraire, Rédiger, Traduire, Qualité des données.",
       "Tapez ce que l'IA doit faire dans la recherche (« adresse », « LEI », « traduire »), ou utilisez les filtres à gauche.",
       "Les tuiles en haut comptent les fonctions actives dans un assistant IA, celles dont tous les tests ont réussi, celles jamais testées et celles à améliorer.",
       "Chaque carte montre ce que fait la fonction, ses tests, son meilleur taux de réussite et les tables qui l'utilisent, avec <b>Ouvrir</b>, <b>Tester</b> et <b>Utiliser sur une table</b>."],
 test_h="Tester une fonction",
 test=["Sur une carte, cliquez <b>Tester</b> (ou ouvrez la fonction et cliquez <b>Tester la fonction</b>).",
       "Cliquez un des boutons <b>Tester avec …</b> : d'abord le modèle de test par défaut de la bibliothèque (GPT-6.1 Terra), puis chaque modèle d'IA de l'administration de l'assistant IA d'EBX encore servi par OpenAI.",
       "Les tests tournent quatre à la fois ; chacun affiche ses valeurs d'exemple et passe à Réussi ou Échoué. Les tests échoués viennent en premier, avec la réponse de l'IA et la réponse attendue.",
       "Les exécutions précédentes restent à gauche : comparez les modèles (par exemple GPT-6.1 Terra, rapide et peu coûteux, et GPT-6.2 Sol, plus approfondi).",
       "<b>Essayer avec vos propres valeurs</b> : tapez des valeurs comme sur un enregistrement et cliquez <b>Ask the AI</b> ; rien n'est enregistré. Les Data Stewards et administrateurs peuvent garder la réponse comme nouveau test (<b>Save as a test</b>), ou en écrire un eux-mêmes. <b>Add more tests</b> l'ouvre ; <b>Review the tests</b> liste les tests de la fonction."],
 use_h="L'utiliser sur une table",
 use=["Cliquez <b>Utiliser sur une table</b>.",
      "<b>1. Choisir la table</b> : espace de données, jeu de données et table dans les listes, et le modèle d'IA (celui qui a les meilleurs résultats de tests est proposé).",
      "<b>2. Choisir les champs</b> : la fonction est générique, ses entrées et sorties sont donc associées aux champs de la table par leur nom ; changez celles qui ne conviennent pas. Les facultatives peuvent rester sur <i>Not used on this table</i> : l'IA n'est alors pas interrogée à leur sujet. Certaines fonctions ont aussi un réglage pour la table (par exemple la langue de traduction).",
      "<b>3. Vérifier et installer</b> : un schéma montre ce que l'IA lit, ce qu'on lui demande et ce qu'elle suggère. Cliquez <b>Installer</b>.",
      "Ou cliquez <b>Download a package for the data model administrator</b> quand le modèle de données ne doit pas être modifié depuis cet écran (SaaS, module en lecture seule, processus de changement) : rien n'est modifié sur le serveur. Pour un modèle de l'assistant de modèles de données, le paquet est l'export du modèle avec la fonction ajoutée à son fichier d'assistant IA : l'administrateur l'importe (modèle de données <i>Actions › Importer un modèle de données › Depuis un document local</i>) puis le publie. Pour un modèle dans un module, le paquet contient le XSD et ses fichiers avec le fichier d'assistant IA à jour, et un README qui dit où il va."],
 use_note="<b>Tables construites dans EBX</b> (Data Model Assistant) : la fonction est active tout de suite. <b>Tables d'un module</b> (fichiers sur le serveur, par exemple les modèles FastTrack) : seul un administrateur installe ; en mode développement le modèle est rechargé aussitôt, sinon au prochain redémarrage d'EBX. Une copie du fichier précédent est toujours gardée.",
 rec_h="Sur un enregistrement",
 rec=["Ouvrez un enregistrement de la table, puis <b>Actions › Assistant IA</b>.",
      "Choisissez l'onglet de la fonction et cliquez <b>Exécuter</b> : les suggestions apparaissent en jaune, avec les explications de l'IA en dessous.",
      "Gardez, modifiez ou annulez chaque suggestion, puis <b>Enregistrer</b>. Rien n'est écrit avant l'enregistrement.",
      "Une fonction ne s'exécute que si les champs qu'elle lit sont remplis sur l'enregistrement."],
 rec_note="Essayez d'abord sur les données de démonstration : la section <b>Essayer sur des données de démonstration</b> de la perspective contient Organisations, Articles, Personnes et Notes, avec les fonctions déjà installées.",
 fn_h="Les fonctions", fn_cols=["N°", "Fonction", "Ce qu'elle fait"],
 adm_h="Pour les administrateurs",
 adm=["<b>Installation</b> : copiez <code>ebx-ai-functions.war</code> dans le dossier <code>webapps</code> de Tomcat. Au démarrage, le module crée l'espace de données AI Functions, la bibliothèque, les données de démonstration, les formulaires et l'explorateur (si le Layout Designer est installé), la perspective, et ouvre l'espace de données aux profils de la perspective. Aucune autre étape.",
      "<b>Clé d'IA pour les tests</b> : les tests appellent OpenAI avec la clé du fichier indiqué dans les Réglages de la bibliothèque (par défaut <code>openai-license.txt</code> dans l'EBX home). La clé n'est jamais stockée dans EBX.",
      "<b>Qui peut modifier la bibliothèque</b> : les administrateurs et les Data Stewards. Autres rôles : <code>-Debx.aifunctions.editors=Steward,AutreRole</code>.",
      "<b>Désactiver des parties</b> : <code>-Debx.aifunctions.perspective=false</code> (pas de perspective), <code>-Debx.aifunctions.grantDataspace=false</code> (pas de permissions sur l'espace de données).",
      "<b>Chaque modification d'un fichier de modèle</b> est tracée dans <code>&lt;EBX home&gt;/ai-functions/changes.log</code>, avec une copie du fichier avant modification dans <code>ai-functions/backups</code>.",
      "<b>Journal</b> : le module écrit ce qu'il installe et modifie dans <code>&lt;EBX home&gt;/ai-functions/ai-functions.log</code> et dans le <code>kernel.log</code> d'EBX (lignes commençant par <code>[ai-functions]</code>).",
      "<b>Modèles d'IA</b> : les fonctions utilisent les modèles de <i>Administration › Administration des assistants IA</i>. Quand OpenAI retire un modèle (GPT-5 et GPT-5 mini en décembre 2026), choisissez-en un actuel ; un modèle qu'EBX ne liste pas se saisit avec <i>LLM type › [custom]</i>, Enregistrer, puis <i>LLM custom type</i>.",
      "<b>Désinstaller</b>, en deux étapes : ouvrez <b>Réglages › Retirer de ce serveur</b> (administrateurs) et cliquez <b>Remove AI Functions from this server</b> ; cela supprime l'espace de données AI Functions, la perspective, les formulaires et l'explorateur du module et ses lignes d'accès. Supprimez ensuite <code>ebx-ai-functions.war</code> du dossier <code>webapps</code> de Tomcat. Les fonctions déjà installées sur vos tables restent et continuent de fonctionner."],
)}


def page(lang, functions):
    t = T[lang]
    ids = ["what", "who", "find", "test", "use", "rec", "fn", "adm"]
    out = [f"<!doctype html><html lang='{t['lang']}'><head><meta charset='utf-8'><meta name='viewport' content='width=device-width,initial-scale=1'>",
           f"<title>{html.escape(t['title'])}</title><style>{STYLE}</style></head><body><main>",
           f"<h1>{html.escape(t['title'])}</h1><p class='lead'>{t['lead']}</p>",
           "<nav>" + "".join(f"<a href='#{i}'>{html.escape(n)}</a>" for i, n in zip(ids, t["nav"])) + "</nav>"]
    out.append(f"<h2 id='what'>{t['what_h']}</h2><div class='cards'>" + "".join(f"<div class='card'>{w}</div>" for w in t["what"]) + "</div>")
    out.append(f"<h2 id='who'>{t['who_h']}</h2><table>" + "".join(f"<tr><th>{a}</th><td>{b}</td></tr>" for a, b in t["who_rows"]) + "</table>")
    out.append(f"<div class='note'>{t['who_note']}</div>")
    for key in ("find", "test", "use", "rec"):
        tag = "ol" if key in ("test", "rec") else "ul"
        out.append(f"<h2 id='{key}'>{t[key + '_h']}</h2><{tag}>" + "".join(f"<li>{x}</li>" for x in t[key]) + f"</{tag}>")
        if key + "_note" in t:
            out.append(f"<div class='note'>{t[key + '_note']}</div>")
    out.append(f"<h2 id='fn'>{t['fn_h']}</h2>")
    for cat in ORDER:
        fs = [f for f in functions if f["category"] == cat]
        if not fs:
            continue
        out.append(f"<h3><span class='tag'>{CAT[lang][cat]}</span></h3><table><tr>" + "".join(f"<th>{c}</th>" for c in t["fn_cols"]) + "</tr>")
        for f in fs:
            out.append(f"<tr><td class='n'>{f['number']}</td><td><b>{html.escape(f['name'])}</b></td><td>{html.escape(f['description'])}</td></tr>")
        out.append("</table>")
    out.append(f"<h2 id='adm'>{t['adm_h']}</h2><ul>" + "".join(f"<li>{x}</li>" for x in t["adm"]) + "</ul>")
    out.append("</main></body></html>\n")
    return "".join(out)


def functions_md(functions):
    def name(x, key):
        return x if isinstance(x, str) else x[key]

    def need(x):
        return isinstance(x, str) or x.get("required", True)

    def names(items, key):
        return ", ".join(name(i, key) + ("" if need(i) else " (optional)") for i in items) or "—"

    out = ["# The functions", "", "Generated from the function pack by tools/build_guide.py; do not edit by hand.", "",
           "Each function is generic: it reads and fills in named values, and **Use on a table** matches them to the fields of your table. "
           "A required value must be filled in on the record (the AI Assistant runs a function only when every field it reads is filled in); "
           "an optional one is used only when your table has a field for it. Settings are chosen once per table. "
           "Every function comes with four to eight tests.", ""]
    for cat in ORDER:
        fs = [f for f in functions if f["category"] == cat]
        if not fs:
            continue
        out += [f"## {CAT['en'][cat]}", "", "| # | Function | Reads | Fills in | Explains (not saved) | Settings | Tests |", "|---|---|---|---|---|---|---|"]
        for f in fs:
            reads = names(f["inputs"], "alias")
            fills = names(f["outputs"], "field")
            explains = ", ".join(v["id"] for v in f.get("virtualOutputs", [])) or "—"
            settings = ", ".join(f"{s['alias']} (default {s['default']})" for s in f.get("settings", [])) or "—"
            out.append(f"| {f['number']} | **{f['name']}** — {f['description']} | {reads} | {fills} | {explains} | {settings} | {len(f.get('testCases', []))} |")
        out.append("")
    return "\n".join(out)


def main():
    functions = json.load(open(PACK, encoding="utf-8"))["functions"]
    docs = os.path.join(os.path.dirname(MODULE_ROOT), "docs")
    if os.path.isdir(docs) and MODULE_ROOT != os.path.dirname(HERE):
        with open(os.path.join(docs, "FUNCTIONS.md"), "w", encoding="utf-8") as f:
            f.write(functions_md(functions))
        print("wrote docs/FUNCTIONS.md")
    os.makedirs(OUT, exist_ok=True)
    for lang, name in (("en", "user-guide.html"), ("fr", "user-guide-fr.html")):
        with open(os.path.join(OUT, name), "w", encoding="utf-8") as f:
            f.write(page(lang, functions))
        print("wrote", name)


if __name__ == "__main__":
    main()
