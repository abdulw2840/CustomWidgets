package com.abdulw2840.customwidgets.root;

import android.os.Bundle;

interface IRootRingerService {
    boolean setRingerModeInternal(int mode);
    Bundle cleanJunkAndBoost();
}
