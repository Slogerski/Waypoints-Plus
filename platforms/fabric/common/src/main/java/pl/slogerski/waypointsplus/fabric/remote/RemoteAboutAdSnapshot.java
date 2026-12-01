package pl.slogerski.waypointsplus.fabric.remote;

import java.util.Optional;

public record RemoteAboutAdSnapshot(Optional<RemoteAboutAd> ad, Optional<RemoteImage> image,
                                    Optional<RemoteImage> avatar) {
    public RemoteAboutAdSnapshot {
        ad = ad == null ? Optional.empty() : ad;
        image = image == null ? Optional.empty() : image;
        avatar = avatar == null ? Optional.empty() : avatar;
    }

    public static RemoteAboutAdSnapshot empty() {
        return new RemoteAboutAdSnapshot(Optional.empty(), Optional.empty(), Optional.empty());
    }
}
