-- Markenbezeichnung „FindMe & ContactMe“ und Betreiberangabe HNP DataTech Consulting GmbH.
-- Angepasste Texte und Vorlagen (abweichend vom Auslieferungsstand) bleiben unverändert.

update system_settings set value = 'FindMe & ContactMe – Verloren. Gefunden. Verbunden.', updated_at = now()
 where key = 'text.footer.de' and value = 'FindMe – Verloren. Gefunden. Verbunden.';
update system_settings set value = 'FindMe & ContactMe – Lost. Found. Connected.', updated_at = now()
 where key = 'text.footer.en' and value = 'FindMe – Lost. Found. Connected.';

update email_templates
   set subject = replace(subject, 'FindMe', 'FindMe & ContactMe'),
       body = replace(body, 'FindMe', 'FindMe & ContactMe'),
       updated_at = now()
 where subject not like '%ContactMe%' and body not like '%ContactMe%';

update email_templates
   set body = replace(body, 'Dein FindMe & ContactMe-Team', E'Dein FindMe & ContactMe-Team\nHNP DataTech Consulting GmbH · https://hnp-datatech.at')
 where language = 'de' and body not like '%hnp-datatech.at%';

update email_templates
   set body = replace(body, 'Your FindMe & ContactMe team', E'Your FindMe & ContactMe team\nHNP DataTech Consulting GmbH · https://hnp-datatech.at')
 where language = 'en' and body not like '%hnp-datatech.at%';
