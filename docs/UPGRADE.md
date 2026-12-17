# Upgrade and rollback

## Upgrade

1. Replace `webapps/ebx-ai-functions.war` with the new war (same name). In development mode Tomcat redeploys it and the module upgrades
   itself within a few seconds; in production mode, restart EBX.
2. At startup the module:
   - in development mode, reloads its own data models when they changed (no restart); in production mode they are read at the restart;
   - upgrades the library: functions of the new pack are added, functions it changed are updated, unless *Keep local changes* is set on
     a function; tests you added yourself are kept; functions the pack retires are deleted when no table uses them, otherwise marked
     Retired; a renamed function's uses, and renamed inputs and outputs, move to the new names;
   - replaces its forms and explorer with the new revision, except rows an administrator renamed;
   - adds menu entries of the new version to the perspective (1.1.0 adds *Remove from this server*) without touching the rest.
3. Functions already installed on tables are not changed. *Used on tables* shows "The function has changed since it was installed" for
   each one whose instructions, fields or AI model changed: open it and choose **Update**.

Test runs, your tests and the tables a function is used on are kept. `<EBX home>/ai-functions/ai-functions.log` lists what was upgraded.

### From 1.0.0 to 1.1.x

- Nothing to do besides replacing the war. The pack goes from 2.1.3 to 2.2.6: 10 functions gained optional inputs and outputs or a
  setting (see [RELEASE-NOTES.md](RELEASE-NOTES.md)); uses on tables keep their field choices.
- OpenAI retired GPT-5 and GPT-5 mini on December 11, 2026. The library's default test model becomes GPT-6.1 Terra. If your AI Assistant
  administration still lists a retired model, change it there ([OPERATIONS.md](OPERATIONS.md#3-configuration)): every function that
  uses it, installed by this module or not, fails until you do.

## Rollback

1. Put the previous war back in `webapps` (production mode: restart EBX).
2. Library rows written by the newer version stay; the older version ignores fields it does not know.
3. A function installed on a module's data model: **Used on tables › Review and install › Remove from the table**, or copy the file from
   `<EBX home>/ai-functions/backups/<module>/` back and refresh the data models.

## Remove the module

See [INSTALL.md › Uninstall](INSTALL.md#uninstall): **Settings › Remove from this server**, then delete the war.
