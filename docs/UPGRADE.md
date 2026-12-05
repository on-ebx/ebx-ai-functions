# Upgrade and rollback

## Upgrade

1. Replace `webapps/ebx-ai-functions.war` with the new war (same name). Tomcat redeploys it.
2. At startup the module:
   - in development mode, reloads its own data models when they changed (no restart); in production mode, restart EBX after replacing
     the war;
   - upgrades the library: functions of the new pack are added, functions it changed are updated, unless *Keep local changes* is set on
     a function; functions the pack retires are deleted when no table uses them, otherwise marked Retired; a renamed function's uses
     move to the new name;
   - replaces its forms and explorer with the new revision, except rows an administrator renamed;
   - adds new menu entries to the perspective without touching the rest.
3. Functions already installed on tables are not changed. *Used on tables* shows "The function has changed since it was installed" for
   each one whose instructions, fields or AI model changed: open it and choose **Update**.

Test runs, results and the tables a function is used on are kept.

## Rollback

1. Put the previous war back in `webapps` (production mode: restart EBX).
2. Library rows written by the newer version stay; the older version ignores fields it does not know.
3. A function installed on a module's data model: **Used on tables › Review and install › Remove from the table**, or copy the file from
   `<EBX home>/ai-functions/backups/<module>/` back and refresh the data models.
4. To remove the module entirely: remove its functions from your tables first (Review and install › Remove), delete the war, then
   delete the AI Functions dataspace, the perspective (Administration › User interface), and the Layout Designer rows labelled
   `(ebx-ai-functions rN)`.
