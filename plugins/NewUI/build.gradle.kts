version = "1.0.4"
description = "A plugin that backports the new Discord UI to Aliucord"

aliucord {
    changelog.set(
        """
        # 1.0.4
        * Aligned the slider with the switches

        # 1.0.3
        * Fixed settings label alignment

        # 1.0.2
        * Added profile effects on the bottom card (no other plugin required)
        * Added profile theme colors on the card
        * Added server tag and status indicator on the card
        * Added a settings page: toggle profile effects, toggle AMOLED theme, adjust corner roundness

        # 1.0.1
        * Added landscape mode
        * Fixed display scaling
        * Fixed floating user card

        # 1.0.0
        * Initial release

        Made by [Adiseq123](https://github.com/Adiseq123)
        """.trimIndent(),
    )

    deploy.set(true)
}
