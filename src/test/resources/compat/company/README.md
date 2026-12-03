# Pre-#279 company fixture

`before-279.ser` was written with the unmodified `SSNewCompany` class compiled
from main e27591e180e95c3aa7c5f5c3b4d4db52a977cf80 (before identity fields were
added). Its serialVersionUID is 1. It is an entirely synthetic company, not user
data. SHA256: `44ed3c31c8a445a92cd06861432439795749e1c489fedcf6777211da84046a0b`.

Fixture values: name `Legacy company before #279`, corporate ID `legacy-id`,
phone `0123`, VAT period 3, legacy rounding-disabled flag true. Other values use
the class's default constructor. An ObjectOutputStream wrote that object; no
replacement or mock identity fields were present in its class descriptor.

The compatibility test must deserialize this frozen fixture unchanged, with the
new fields absent/null, rather than regenerate it from the current class.
