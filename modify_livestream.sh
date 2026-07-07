awk 'NR<159 || NR>218 {print} NR==159 {
    print "                // Bottom Overlay"
    print "                LivestreamInteractionOverlay("
    print "                    modifier = Modifier.align(Alignment.BottomCenter),"
    print "                    onTipClick = { showTipDrawer = true },"
    print "                    onCloseClick = { isLive = false },"
    print "                    earnedJap = earnedJap"
    print "                )"
}' app/src/main/java/com/example/features/livestream/ui/LivestreamScreen.kt > temp.kt && mv temp.kt app/src/main/java/com/example/features/livestream/ui/LivestreamScreen.kt
