# GameSpace

chaldeaprjkt's GameSpace is an alternative to the Google's proprietary implementation of the Game Dashboard with a goals of providing basic user-interface for the [Android Game Mode API](https://developer.android.com/games/gamemode/gamemode-api).

On Scalar it runs on what Android already ships, so most of the original patches are no longer needed. It requires:

- `config_systemGameService` set to `org.scalar.gamespace`, as in [vendor/scalar](https://github.com/prjkt-scalar/android_vendor_scalar)
- a few changes in [frameworks/base](https://github.com/prjkt-scalar/android_frameworks_base): the system may set the category of any app, `DISABLE_BACK` also blocks the back gesture, the screen recording control service is enabled, and the three finger screenshot is there for the switch that pauses it in games

## License

This work is licensed under [Apache 2.0 License](LICENSE.md).
