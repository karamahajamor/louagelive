# LouageLive – Réservation et suivi en temps réel des louages

Mini-projet du module **Développement d'applications réparties** – LSI 3, Faculté des Sciences de Sfax, 2026-2027.

**Binôme :** Karama Hajamor · Baha Essid

## Le problème

Un louage ne part que lorsque ses 8 places sont occupées. Le voyageur ne sait jamais
s'il attendra 5 minutes ou 2 heures. LouageLive permet de **réserver une place à distance**,
de **suivre le remplissage en direct** et d'**être prévenu du départ**.

## Architecture

![Architecture](docs/architecture.png)

| Technologie | Rôle dans LouageLive | Pourquoi ce choix |
|---|---|---|
| **RMI** | Réserver, annuler, confirmer sa présence, estimer l'attente | Appels métier synchrones entre programmes Java |
| **JMS** (ActiveMQ) | Topic par trajet (états, alertes), topic des positions, queue de confirmation par voyageur | Diffusion asynchrone sans que le serveur connaisse les abonnés |
| **JNDI** | Lookup de la ConnectionFactory et des destinations (`jndi.properties`) | Configuration externalisée : changer de broker sans toucher au code |
| **UDP** | Positions GPS des chauffeurs toutes les 3 s | Données fréquentes et vite périmées : une perte est tolérable |
| **TCP** | Chat multi-clients par louage | Messages fiables et ordonnés |
| **CORBA** | Panneau d'affichage des départs (IDL commun Java / Python) | Interopérabilité entre langages |

## Démo

![Démo](docs/demo.png)

## Fonctionnalités

- Réservation à distance, protégée contre la double réservation (`synchronized`)
- Expiration automatique d'une réservation non confirmée (60 s en démo)
- Barres de remplissage mises à jour en direct dans toutes les fenêtres
- Estimation du temps avant départ selon l'heure (heures de pointe)
- Carte des louages en route, alimentée par le GPS des chauffeurs
- Détection de perte de signal GPS (alerte après 10 s sans position)
- Arrivée automatique d'un louage sans GPS, pour ne jamais bloquer la file
- Chat entre le chauffeur et ses passagers
- Panneau d'affichage de la station, tolérant aux pannes (reconnexion automatique)

## Prérequis

- **JDK 8 avec JavaFX** : Liberica JDK 8 Full (CORBA a été retiré à partir de Java 11)
- **IntelliJ IDEA** + Maven
- **ActiveMQ 5.16.7** (compatible Java 8), ou Docker : `docker compose up -d`

## Lancement (dans cet ordre)

1. Broker JMS : `bin\activemq start` (ou `docker compose up -d`)
2. Service de nommage CORBA : `<JDK8>\bin\orbd -ORBInitialPort 1050`
3. Panneau : `tn.fss.louagelive.display.PanneauJava`
4. Serveur : `tn.fss.louagelive.server.StationServer`
5. Chauffeur : `tn.fss.louagelive.client.chauffeur.ChauffeurSimulator TUN-1`
6. Voyageur : `tn.fss.louagelive.client.voyageur.VoyageurApp` (plusieurs instances possibles)

Console ActiveMQ : http://localhost:8161/admin (admin / admin)

## Structure du projet

```
src/main/java/
├── LouageLive/                    classes générées par idlj (stubs, skeletons)
└── tn/fss/louagelive/
    ├── common/                    modèles Serializable, interface RMI, configuration
    ├── server/                    serveur RMI de la station
    │   ├── jms/                   publication JMS
    │   ├── udp/                   réception des positions
    │   ├── tcp/                   serveur de chat
    │   └── corba/                 client CORBA vers le panneau
    ├── client/
    │   ├── jms/                   abonnements JMS
    │   ├── tcp/                   client de chat
    │   ├── voyageur/              interface JavaFX
    │   └── chauffeur/             simulateur GPS + chat
    └── display/                   panneau CORBA en Java
src/main/resources/jndi.properties configuration JNDI
idl/panneau.idl                    contrat CORBA commun
```

## Répartition du travail

| Membre | Contributions |
|---|---|
| Karama Hajamor | RMI, JMS, JNDI, interface JavaFX, README |
| Baha Essid | CORBA, UDP, TCP, simulateur chauffeur, Docker |

## Démo vidéo

*(lien à ajouter)*