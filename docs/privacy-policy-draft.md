# DRAFT privacy policy: RISE Recipes and RISE DC Transit

> **Draft. Not published, not legal advice, not approved by anyone.** It describes what the code did on 2026-12-23.
> Someone who can speak for RISE, and a lawyer, must review it. Every `TODO` needs an answer before it's used.
> Notes for reviewers are in quotes like this one and don't belong in the published text.

- Publisher: TODO (the legal name of whoever publishes the apps)
- Contact for privacy questions: TODO
- Takes effect on: TODO
- Published at: TODO (the web address both stores will link to)

## In short

- There are no accounts. The apps don't ask for a name, an email address or a phone number.
- There are no ads, and no analytics or crash reporting tools.
- Recipes, grocery lists, places and photos of places are saved on the device. We have no server that stores them.
- To plan a trip, the Transit app sends where the trip starts, which is often where the person is, and where it ends to a route planning service.
- What is typed in the Transit app's search box, or as the address when adding or editing a location, is sent to a search service, as it is typed.
- Any internet service an app talks to also sees the device's IP address, as with any website.

## What stays on the device

**RISE Recipes** saves recipes that were added, grocery lists, the recipe and step someone is on, and settings.

**RISE DC Transit** saves places (name, address, position and photo), the trip being followed, which step it is on, and a copy of the list of Metro stations.

- A planned trip includes positions and streets near where the person started. It is deleted when the trip ends. If the app was closed during a trip, it is kept so the person can keep going, and deleted the next time the app starts more than 12 hours later.
- Photos of places are made smaller and lose their hidden details, such as where they were taken. They are not sent anywhere by the app.
- While a trip is followed, the app reads the device's location about every 2 seconds to know when to show the next step. Those readings are not saved, and the app doesn't send them to us. The map moves with the person. On Android, the map service is asked for the areas along the way. On iPhone and iPad, Apple Maps handles the map, under Apple's own terms.

Steps are read aloud by the device's own voices. The app picks voices that work without the internet.

### Backups

| | Android | iPhone and iPad |
| --- | --- | --- |
| RISE Recipes | Saved data can be part of the device's Google backup, and can move to a new device | Saved data can be part of an iCloud or computer backup |
| RISE DC Transit | Left out of backups and of transfers to a new device | Places and trips can be part of an iCloud or computer backup. Photos of places are left out |

> Whether Recipes should be backed up on Android is still undecided. The iPhone column follows from where the app saves data (user defaults) and hasn't been tested on a device.

## What the Transit app sends

| When | What | To |
| --- | --- | --- |
| A place is opened or a trip is planned | The position of the start and of the end, and the time | Transitous (transitous.org) |
| Someone types in the search box, even to find a place they saved, or types the address when adding or editing a location | The text, about half a second after they stop typing | Photon (photon.komoot.io), run by komoot |
| The map is shown on Android | Which area of the map to load. It is around the person and the place | OpenFreeMap (openfreemap.org) |
| The map is shown on iPhone or iPad | Handled by Apple Maps, under Apple's own terms | Apple |
| Metro and bus arrival times are shown | The codes of the station or bus stop | Our server, which asks WMATA |
| A place is opened or a trip is planned | A request for the list of stations, with nothing about the person | Our server, which asks WMATA |

What those services say about it, read on 2026-12-23:

- **Transitous** keeps logs for up to 2 days. They include the IP address and the address of the request, which contains the start and the end of the route.
- **OpenFreeMap** says its normal logs have no IP addresses or request addresses. Its error logs may have both.
- **Photon:** we found no statement about what it keeps. TODO: ask komoot.

The web version doesn't use the device's location or show a map, and doesn't keep photos.

## What the Recipes app sends

In the version for the public, nothing about the person: Snap & Cook is switched off.

> The next part is only true once Snap & Cook is switched on (Ticket 4). If the apps are released without it, take it out, along with what "Our server" says about Gemini and Snap & Cook, and Recipes' camera under "Permissions".

With Snap & Cook, the photo someone takes of their food is made smaller, loses its hidden details, and is sent to our server. Our server sends it to Google's Gemini service, which suggests recipes. Our server doesn't save the photo. Google says that for paid use it doesn't use the photo to improve its products, and that it keeps what is sent and the reply for a limited time to detect misuse.

> - Free use of Gemini is different: Google may use the photos, and people may look at them. The public version must use a paid key. TODO: confirm that the production key is on a paid plan.
> - Gemini's terms don't allow apps directed at people under 18, or likely to be used by them. TODO: confirm this fits who uses the app.
> - When a suggested recipe is turned down by our safety check, its title and the reason are written to the server's log, without the photo.

## Our server

Our server runs on Google Cloud (Firebase) in the United States. It exists so that the keys for WMATA and Gemini aren't inside the apps.

- WMATA gets the station or stop code from our server, not from the device, so it doesn't see the device's IP address.
- To check that a request comes from the real app, the app uses Firebase App Check. That uses Google Play Integrity on Android, Apple's App Attest on iPhone and iPad, and Google's reCAPTCHA Enterprise on the web. Those services look at the device or the browser to do it. Google says App Check doesn't keep what they send.
- To limit how often the server is used, it counts requests under a scrambled form of the App Check pass, which changes often and holds no name or position. The counts are marked to be deleted within minutes, or about 20 minutes for Snap & Cook. Google's clean-up can take longer.
- Google Cloud keeps its own logs of requests to our server.

> TODO: check in the Google Cloud console what the request logs hold (they normally include the IP address and the request address, so also station codes) and how long they are kept, and say so here. Check that the automatic deletion of the counts is switched on in production (functions/README.md).

## Permissions

- **Location** (Transit): to plan a trip from where the person is, and to follow it. Only while the app is in use.
- **Camera** (iPhone and iPad): for photos of places in Transit, and for Snap & Cook in Recipes. On Android the apps open the phone's own camera app, so they don't ask for this.

The apps work with these turned off, but the parts that need them don't.

## Seeing and deleting data

Recipes, lists and places can be changed and deleted in the apps. Removing an app removes what it saved on the device. For the web version, clear the site's data in the browser. Backups are managed in the device's own settings. TODO: how to ask about data held by the services above, and who answers.

## Children

TODO: who the apps are for, and their ages. The code doesn't ask for an age.

## Changes

TODO: how people will be told when this changes.

---

# Draft answers for the stores

Based on the same code, for the Android and iOS versions as they are now, with Snap & Cook off. Whoever submits the apps is responsible for the answers and must check them against each store's current definitions.

| Data | RISE Recipes | RISE DC Transit | Google Play: Data safety | App Store: privacy labels |
| --- | --- | --- | --- | --- |
| Precise location | No | Yes: the start of a trip goes to Transitous. On Android the map area goes to OpenFreeMap | Collected, for app functionality, not optional for planning a trip. Shared: TODO, see below | Collected, for app functionality. Linked to the person: yes, see below. Not used for tracking |
| Searches in the app | No | Text typed in the search box, or as the address when adding or editing a location, goes to Photon | Collected, for app functionality, optional | TODO: depends on whether Photon keeps it |
| Photos | No, until Snap & Cook is on | No, they stay on the device | Not collected | Not collected |
| Names, contacts, health, money, messages | No | No | Not collected | Not collected |
| Device or other IDs | No | Not read by our code. App Check sends proof about the device or app | TODO: check Firebase's guidance for App Check | TODO: the same |
| Analytics, crash reports | No | No | Not collected | Not collected |

- **Encrypted while sent:** yes. Every address the apps call starts with https.
- **Tracking or ads:** none.
- **Shared (Google Play):** Transitous, Photon and OpenFreeMap aren't working for us under a contract. Google leaves out some transfers that the person asks for. TODO: decide whether planning a trip counts.
- **Linked to the person (App Store):** the app sends no name or ID, but Transitous's logs hold the IP address next to the position. Apple counts data as linked unless steps are taken to prevent it, so the draft answer is yes. TODO: confirm.
- **Asking for deletion (Google Play):** there is no account and no way in the app to ask the outside services to delete anything. TODO.
- **When Snap & Cook is switched on:** Recipes must then answer yes for photos in both stores, and `iosApp/Recipes/iosApp/PrivacyInfo.xcprivacy` must list them. Recipes would then also use App Check, to send photos to our server, so its "Device or other IDs" answer and that file must be looked at again. TODO: check Firebase's guidance for App Check, as for Transit.
- The iOS answers must match `iosApp/<App>/iosApp/PrivacyInfo.xcprivacy`.

Sources, read on 2026-12-23: [Transitous](https://transitous.org/privacy/), [OpenFreeMap](https://openfreemap.org/privacy/), [Gemini API terms](https://aistudio.google.com/docs/terms), [Firebase](https://firebase.google.com/support/privacy), [Apple's definitions](https://developer.apple.com/app-store/app-privacy-details/), [Google Play's definitions](https://support.google.com/googleplay/android-developer/answer/10787469).
