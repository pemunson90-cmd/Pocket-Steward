# Shared-file Save a Copy repair

Source baseline: upgrade/app-completion at 12b85d7e13095c34e9a9cd3a37f146ef0eb211f5. The exact installed phone revision is not confirmed. Pat reported that Grok offered Share only, and Pocket Steward's reviewed import failed while creating the destination subfolder. Its folder-protection scan queried the Android provider root and Android denied access. The next planned Copy also failed because its expected parent was unavailable.

The Share screen now offers two distinct choices. Save a copy handles one selected file using Android's Create Document picker. The copy runs immediately while the incoming read grant is available, confirms the byte count, and uses plain failure text. The original is never opened for write, unlinked, moved, or replaced. The picker may create an empty file before returning; a write error may leave an incomplete copy. The app reports that possibility rather than silently deleting content or claiming success.

Organize copies and review retains the existing plan, review, durable task, recovery, conflict and full ancestry protection rules unchanged. This patch does not relax protected-folder ancestry or apply the explicit system picker grant to background filing.

Ready for separately authorized build and device check, not performed: share a Grok text file, select Save a copy, choose the target folder in the Android picker, confirm byte-identical contents and the unchanged Grok original, then verify a canceled picker doesn't report success. Use a disposable input for a denied or expired share if specifically approved. No APK, test, or installed-device claim.
