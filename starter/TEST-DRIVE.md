# First-developer test drive

Give the tester **STICK-starter.zip** and the runtime JAR. Ask them to follow
README.md without a walkthrough. This is a test of the starter, not the tester.

1. Unzip and use Gradle's `runClient` to open **/stickstarter preview** in a local world.
2. Switch between Empty, Edited and Invalid. Use **Tab**, type a valid label,
   and press **Enter** to apply it. Resize to a small window at GUI Scale 2.
3. With the preview open, replace the lantern with a soul lantern and adjust
   a visible label. Save and verify the edited screen without rebuilding.
4. Type a deliberate wrong action name. Check that the last valid screen
   stays visible and use the in-game diagnostic to fix the mistake. Run the
   offline wiring check too.

Have them record time to first working screen separately from Java setup,
dependency downloads and game launch. On a prepared setup, aim for a working
screen in ten minutes or less. Note the first step that needed help, anything
unreadable on their screen, and whether they would use Stone unchanged or
replace it. A useful beta signal is someone who can make and debug their own
small variation without help. A successful internal smoke test is not a
substitute for this outside test.
