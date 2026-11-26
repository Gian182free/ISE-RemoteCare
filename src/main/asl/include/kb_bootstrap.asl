// Idempotent clinical domain bootstrap aligned with remotecare_doman.pl STRIPS model.

kb_loaded(false).

+!load_medical_kb
   :  kb_loaded(true)
   <- true.

+!load_medical_kb
   <- -+kb_loaded(true);
      +requires_resource(yellow, teleconsult);
      +requires_resource(red, icu_bed).