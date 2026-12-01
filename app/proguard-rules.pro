# Ackpine 0.25.4 stores install failures with Java serialization. Its base class
# derives its serialVersionUID from its class signature, including interfaces.
-keep,includedescriptorclasses class ru.solrudev.ackpine.installer.InstallFailure { *; }
-keep interface ru.solrudev.ackpine.session.Failure
