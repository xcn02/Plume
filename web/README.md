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

Les échanges manuels se font aussi par fichiers. Un effacement des données du site efface les copies et modifications locales encore en attente.

## GitHub Pages

Dans **Settings → Pages**, sélectionner **GitHub Actions** comme source. Le workflow
**Publish Plume Web** construit et publie le dossier `web/dist`. Il peut être lancé manuellement
dans **Actions**. L’adresse prévue est https://xcn02.github.io/Plume/.

Le service worker conserve les fichiers de l’application sur l’appareil après un premier
chargement. Pages héberge les fichiers de l’application. Les notes restent dans le navigateur
où elles ont été créées ou importées.

## Travailler dans un dossier synchronisé

Dans **Paramètres → Stockage synchronisé**, choisir la source. Plume ouvre les fichiers
TXT/Markdown du dossier et son index Android. La commande **Synchroniser** vérifie les
versions et réécrit les fichiers modifiés dans le stockage choisi. Les notes purement
locales restent dans leur propre espace. IndexedDB conserve une copie de travail et les
modifications en attente. En cas de conflit, ouvrir **Notes à vérifier** pour comparer avant
de choisir la version. La corbeille du Web masque la copie locale.

- **kDrive / WebDAV.** Utiliser l’adresse WebDAV HTTPS du dossier exact, l’identifiant
  et un mot de passe d’application. Le serveur doit répondre au prévol CORS pour
  `https://xcn02.github.io`, autoriser `PROPFIND`, `GET`, `PUT` et leurs en-têtes
  (`Authorization`, `Depth`, `Content-Type`, `If-Match`, `If-None-Match`). Pour modifier
  un fichier existant, un ETag fort doit être fourni par le serveur. Voir le
  [guide WebDAV kDrive](https://www.infomaniak.com/fr/support/faq/2409/se-connecter-a-kdrive-par-webdav).
- **Google Drive.** Coller le lien privé du dossier Plume, puis cliquer sur **Autoriser et ouvrir ce dossier**.
  Le bouton **Choisir dans Google Drive** affiche les dossiers déjà accessibles après autorisation. Le lien identifie le dossier
  et l’autorisation Google détermine les fichiers visibles. Pour déployer Plume Web sur
  un autre domaine, ajouter son origine JavaScript au client OAuth Web dans Google Cloud
  et, si nécessaire, définir `VITE_GOOGLE_WEB_CLIENT_ID` à la compilation. L’origine à
  autoriser pour la publication actuelle est `https://xcn02.github.io`. Active aussi
  Google Drive API dans le projet de ce client. Avec la portée `drive.file`, les
  autorisations accordées au projet Android ne donnent pas automatiquement accès
  aux mêmes fichiers si le client Web est dans un autre projet.
  Reconnecter Drive si le jeton expire.
- **Dossier sur l’ordinateur.** Dans un navigateur compatible, sélectionner le
  dossier synchronisé par un client de stockage ou disponible via un lecteur réseau.

Les mots de passe WebDAV et jetons Google restent en mémoire pendant la session. Le dépôt
et GitHub Pages servent le code de Plume. Si un serveur bloque les requêtes du navigateur,
un site statique ne peut pas forcer l’accès à ce serveur. Les notes chiffrées du coffre
sont exclues de ce parcours.

Les notes Web peuvent conserver des images JPEG, PNG, WebP et GIF dans le
stockage du navigateur. Les dossiers Plume locaux et WebDAV synchronisent les
fichiers dans `.plume-assets` et leurs références dans `.plume-index.json`.
Dans une note Markdown, le bouton d’insertion ajoute une référence compatible
avec Android et l’aperçu affiche l’image du dossier Plume. L’export texte ou
Markdown contient le texte et les références éventuelles. Le transfert des
fichiers d’images par Google Drive reste à ajouter.

Les images sont insérées au curseur dans les notes simples et Markdown. Le
lecteur Markdown les affiche entre les blocs de texte pendant l’édition. Le
réglage de largeur est sauvegardé avec la pièce jointe. Les images déjà placées
peuvent être ouvertes directement dans le texte.

Les paramètres proposent une sauvegarde et une restauration ZIP dans le format
Plume Android (index, notes et images publiques). L’export d’une note propose
Markdown, texte, HTML autonome, PDF via la boîte d’impression du navigateur et
ZIP avec les images. Pour modifier directement un dossier de l’ordinateur,
utilise le bouton d’accueil dans un navigateur compatible avec l’accès aux
dossiers.
