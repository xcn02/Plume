# Plume 🪶

**Plume** est une application de prise de notes moderne, légère et orientée confidentialité, conçue **hors ligne d'abord** (*offline-first*) pour **Android** (Kotlin, Jetpack Compose, Material Design 3) et le **Web** (PWA React/Vite).

Elle réunit dans une interface épurée l'édition de notes enrichies et Markdown, le **dessin à main levée**, les **notes vocales**, la **gestion de tâches**, une **synchronisation multi-fournisseurs** et un **coffre-fort chiffré AES-256-GCM**.

- **Version actuelle :** `2.0` (Android `versionCode 9` · Web `2.0.0`)
- **Code source :** [github.com/xcn02/Plume](https://github.com/xcn02/Plume)
- **Version Web (GitHub Pages) :** [xcn02.github.io/Plume](https://xcn02.github.io/Plume/)

---

## ✨ Fonctionnalités principales

### 📝 Édition & organisation
- **Éditeur visuel par blocs & mode Markdown** : rédigez naturellement avec une mise en forme riche (titres H1–H6, gras, italique, souligné, barré, code, citations, encadrés/callouts, tableaux, séparateurs, listes à puces/numérotées, listes à cocher et retraits) et basculez vers la source Markdown depuis le menu.
- **Barre rapide de sélection** : formatez rapidement le texte sélectionné sans quitter le contexte de lecture.
- **Insertions au curseur** : ajoutez images, dessins, notes vocales, fichiers audio, blocs de code, encadrés ou séparateurs exactement à la position du curseur.
- **Organisation complète** : couleurs personnalisables, tags, épingles, archivage, recherche globale et dans la note, modèles réutilisables, historique des versions et corbeille avec restauration.
- **Collage intelligent** : nettoyage automatique du contenu HTML/riche copié depuis le presse-papiers.

### 🎨 Dessin, Vocal & Tâches (Plume 2.0)
- **Dessin intégré** : toile plein écran au doigt ou au stylet avec stylo, crayon, surligneur, outil de sélection (déplacement et suppression), gomme partielle ou par trait complet, styles de grille (aucune, lignes, quadrillage), zoom flottant (50 % à 300 %) et annuler/rétablir.
- **Notes vocales hors ligne** : enregistrement audio intégré, import de fichiers audio et lecteur intégré avec réglage de la vitesse de lecture.
- **Tâches & checklists** : onglet **Tâches** dédié regroupant les éléments de listes à cocher et leur suivi, activable ou masquable dans les paramètres de fonctionnalités sans supprimer vos données.

### 🔄 Synchronisation & fichiers locaux
- **Multi-fournisseurs** : dossiers synchronisés (SAF, compatible **kDrive** et **DAVx5**), **WebDAV** (Nextcloud, etc.), **CalDAV** (`VJOURNAL`) et **Google Drive**.
- **Gestion des conflits** : comparaison côte à côte avec choix de la version locale, distante, fusion manuelle ou conservation des deux copies.
- **Espace de travail local** : ouverture et édition directe de fichiers `.md` et `.txt` dans un dossier local (ex. `Documents/MarkText`).
- **Sauvegarde & export** : export en Markdown, texte brut, HTML autonome, PDF (impression), RTF ou archive ZIP compatible Android/Web.

### 🔒 Confidentialité & widgets
- **Coffre-fort privé chiffré** : protection des notes sensibles par chiffrement **AES-256-GCM**, déverrouillage biométrique (empreinte / visage) et raccourci secret depuis la recherche.
- **Widgets d'écran d'accueil** (Android) : widgets de note complète et post-it colorés configurables sur l'écran d'accueil.
- **Application multilingue** : français, anglais et espagnol.

---

## 📜 Historique des versions

### v2.0 — Refonte majeure : Dessin, Vocal, Tâches & Éditeur amélioré
- **Nouveaux modules intégrés (Android & Web)** :
  - **Dessin** : éditeur vectoriel complet avec outil de sélection (déplacer/supprimer), gomme partielle ou trait complet, grilles et zoom flottant (`50 % – 300 %`).
  - **Notes vocales** : enregistreur audio hors ligne, import de fichiers audio et lecteur avec contrôle de la vitesse.
  - **Tâches** : vue dédiée aux tâches issues des checklists, activable/désactivable dans les paramètres.
- **Éditeur retravaillé** :
  - Titre de la note épinglé dans la barre supérieure et bouton **Annuler** directement accessible en haut.
  - Insertion au curseur pour les blocs de code, encadrés, séparateurs, tableaux, images, dessins et fichiers audio.
  - Application des titres et listes limitée à la ligne/sélection active, prise en charge des retraits de paragraphes et citations, et barre rapide flottante sur la sélection.
  - Gestion des styles de titres simplifiée depuis le bouton de formatage de la barre d'outils (sans badges H1/H2 parasites).
- **Interface allégée** :
  - Tags remontés sous la barre supérieure (correction du double `+` sur Android).
  - Bouton **Épingler** déplacé à côté de l'aperçu (œil).
  - Menu **⋮** regroupé en trois sections séparées, avec une entrée unique **+ Insérer…** (feuille dédiée sur Android, sous-menu dépliable sur le Web).
- **À propos** : ajout du lien direct vers le dépôt GitHub dans les paramètres (Android & Web).
- **Correctifs Web** : résolution de la hauteur de l'éditeur de dessin (`100dvh`), correction des clés de traduction et ajout du support `disabled` sur les boutons icônes.

### v1.7 — Éditeur par blocs, Web & fiabilisation de la synchronisation
- Consolidation de la parité entre l'application Android et **Plume Web** (PWA avec stockage IndexedDB).
- Améliorations de l'éditeur enrichi/Markdown, gestion des liens internes, tableaux GFM, images redimensionnables et export RTF/ZIP.
- Renforcement de la synchronisation SAF/WebDAV/Google Drive et de la gestion des conflits.

### Versions précédentes (1.x)
- Création de l'application Android hors ligne (Kotlin, Jetpack Compose, Material 3).
- Support des notes simples (`.txt`) et Markdown (`.md`), couleurs, tags, épingles, corbeille et historique des versions.
- Intégration du coffre-fort chiffré AES-256-GCM avec biométrie, widgets écran d'accueil, collage intelligent et édition directe de fichiers locaux.

---

## 🛠️ Compiler & exécuter

### Android
Prérequis : JDK 17+ et SDK Android configuré.

```sh
bash gradlew :app:testDebugUnitTest :app:assembleDebug
```

L'automatisation CI/CD est configurée via GitHub Actions (`.github/workflows/build-apk.yml`) avec prise en charge de clés de signature hors ligne (`OFFLINE_KEYSTORE_BASE64`, `OFFLINE_KEYSTORE_PASSWORD`, `OFFLINE_KEY_ALIAS`, `OFFLINE_KEY_PASSWORD`).

### Plume Web
La [documentation dédiée à la version Web](web/README.md) détaille l'installation locale, l'import de dossiers Android, le déploiement GitHub Pages et la configuration WebDAV/Google Drive.

```sh
# Node.js 22+ requis
npm --prefix web ci
npm --prefix web run dev      # http://localhost:5173
npm --prefix web run build    # Compilation TypeScript + Vite dans web/dist
npm --prefix web run preview  # Aperçu du build de production (service worker)
```

Tests unitaires Web :

```sh
node --experimental-strip-types --test web/tests/plumeWeb.test.ts
```

---

## 🧪 Vérifier la synchronisation Android

Pour tester la migration Room, installer une APK issue de la version précédente, créer des notes et un historique, puis mettre à jour avec une APK signée par la même clé. Vérifier que les notes, la corbeille et l'historique sont toujours accessibles.

### SAF et kDrive

1. Dans les paramètres de Plume, sélectionner un dossier kDrive dédié aux essais via **« Dossier synchronisé (SAF) »**.
2. Créer et synchroniser une note. Noter le nom du fichier et le nombre de notes.
3. Modifier le fichier depuis kDrive sur ordinateur. Après propagation, synchroniser deux fois. Vérifier le texte dans la note d'origine, le nombre de notes et le nom du fichier.
4. Modifier les deux versions avant synchronisation. Vérifier le conflit signalé et la présence des deux contenus dans Plume et kDrive. Ouvrir **« Conflits SAF »** dans les paramètres, comparer les deux versions puis choisir la version locale, la version distante, la fusion manuelle ou la conservation des deux.
5. Couper la connexion pendant une synchronisation, relancer Plume puis rétablir la connexion. Vérifier la reprise et l'absence de doublon.
6. Renommer le fichier dans kDrive. Vérifier que Plume conserve l'identité lorsque le fournisseur conserve l'identifiant du document.
7. Supprimer une note dans Plume après avoir modifié son fichier dans kDrive. Vérifier que Plume conserve le fichier et propose de restaurer la version distante ou de confirmer la suppression.
8. Supprimer un fichier dans kDrive, puis confirmer son absence dans **« Conflits SAF »**. Restaurer la note depuis la corbeille et vérifier qu'un seul fichier apparaît.
9. Ajouter du gras à une note simple déjà synchronisée en TXT. Après synchronisation, vérifier que le fichier Markdown contient le texte formaté et que Plume conserve l'éditeur visuel.

Pour **Nextcloud**, utiliser l'URL WebDAV indiquée dans les paramètres de fichiers du compte et un mot de passe d'application, sur une collection dédiée.

### Configuration Google Cloud (Google Drive)

1. Sélectionner le projet portant les clients OAuth Plume. Dans **API et services → Bibliothèque**, activer **Google Drive API**.
2. Dans **Google Auth Platform → Clients**, vérifier le client de type **Android** pour le package `com.aistudio.plume.vkmrqp`. Ajouter un client pour chaque certificat servant à signer une variante testée (`bash gradlew :app:signingReport` pour un build local).
3. Vérifier le client de type **Application Web** du même projet. Dans `app/src/main/res/values/strings.xml`, `google_web_client_id` doit correspondre à son ID public.
4. Dans **Google Auth Platform → Audience**, si l'application est externe et en mode test, ajouter le compte de test. Vérifier dans **Data Access** que la portée `https://www.googleapis.com/auth/drive.file` est bien demandée.
5. Installer l'APK correspondant au certificat configuré, connecter Drive dans Plume, accepter l'autorisation, lancer une première synchronisation et vérifier le comportement après révocation de l'accès.

Voir aussi : [Configuration des identifiants OAuth Google](https://developers.google.com/workspace/guides/create-credentials).

---

## 📄 Licence & auteur

Créé par **xcn (xcn02)** — projet open-source conçu pour la productivité personnelle et la souveraineté des données.

- Dépôt : [https://github.com/xcn02/Plume](https://github.com/xcn02/Plume)
- Documentation Web : [web/README.md](web/README.md)
