# First-developer test drive

Give the tester **STICK-starter.zip** and the runtime JAR. Ask them to follow
README.md without a walkthrough. This is a test of the starter, not the tester.

1. Unzip and use Gradle's `runClient` to open **/stickstarter preview** in a local world.
2. Switch between Empty, Edited and Invalid. Try **Apply label** while empty:
   the screen should explain what is missing and put the cursor in the name
   field without saving. Type a valid label and press **Enter** to apply it.
   Resize to a small window at GUI Scale 2.
3. With a name still in the field, open **Choose light**, filter for **soul**,
   and select a result. Cancel once, then reopen and use **Use light** to
   confirm. In both cases the name draft should stay. When opened from the
   keyboard, cancel should return to **Choose light**. After confirming, the
   name field should accept typing without an extra click.
4. Adjust the **Choose light** caption in the template. Save and verify
   the edited caption without rebuilding.
5. Type a deliberate wrong action name. Check that the last valid screen
   stays visible and use the in-game diagnostic to fix the mistake. Run the
   offline wiring check too.
6. While paused in a singleplayer world, open **Mods → STICK Starter → Config**.
   Change a slider and open **Preview**. The modal should leave the world
   paused. Close it, cancel the settings, then reopen Config and confirm the
   slider reverted. Change it again, click **Apply**, and reopen Config.
   The new value should persist for this client session. Both Cancel and
   Apply should return to the Mods list.

Have them record time to first working screen separately from Java setup,
dependency downloads and game launch. On a prepared setup, aim for a working
screen in ten minutes or less. Note the first step that needed help, anything
unreadable on their screen, and whether they would use Stone unchanged or
replace it. A useful beta signal is someone who can make and debug their own
small variation without help. A successful internal smoke test is not a
substitute for this outside test.
