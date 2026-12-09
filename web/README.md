# Plume Web

Version Web de Plume, avec les polices et les thèmes d’Android. La bibliothèque, la recherche,
les notes simples, l’éditeur Markdown, les couleurs, les tags, les épingles et la corbeille
fonctionnent dans le navigateur. Les notes sont enregistrées dans IndexedDB sur cet appareil.

## Lancer le Web

Depuis la racine du dépôt, utiliser Node.js 22 ou une version ultérieure.

```sh
npm --prefix web ci
npm --prefix web run dev
```

Ouvrir http://localhost:5173. Pour tester le service worker et l’installation, utiliser la
version de production.

```sh
npm --prefix web run build
npm --prefix web run preview
```

## Importer des notes Android

Dans **Paramètres → Importer un dossier Plume**, sélectionner le dossier exporté ou synchronisé
depuis Android. Les fichiers `.txt` et `.md` du dossier et son éventuel `.plume-index.json` sont lus.
On peut aussi sélectionner les fichiers ensemble via **Importer des fichiers**.
L’import conserve les identifiants et les métadonnées disponibles. Une version modifiée
réimportée est conservée à côté de la version déjà présente. Dans l’éditeur, **Options → Exporter**
enregistre une copie TXT ou Markdown sur l’ordinateur.

Les échanges de cette version se font par fichiers. La synchronisation cloud et l’ouverture du
coffre-fort Android restent à ajouter. Un effacement des données du site efface les notes locales.

## GitHub Pages

Dans **Settings → Pages**, sélectionner **GitHub Actions** comme source. Le workflow
**Publish Plume Web** construit et publie le dossier `web/dist`. Il peut être lancé manuellement
dans **Actions**. L’adresse prévue est https://xcn02.github.io/Plume/.

Le service worker conserve les fichiers de l’application sur l’appareil après un premier
chargement. Pages héberge les fichiers de l’application. Les notes restent dans le navigateur
où elles ont été créées ou importées.
