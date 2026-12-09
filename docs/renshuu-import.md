# Import mastered vocabulary from Renshuu

Hikoboshi can mark words with **90% or higher average mastery** in Renshuu as known locally. This is not Renshuu’s lightbulb “known” list. Nothing syncs automatically.

1. In Renshuu, go to **Tools → Renshuu API** for your personal API key. In Hikoboshi, go to **Settings → Permissions and integrations (権限と連携) → Renshuu連携**, and save the key there.
2. In the same settings category, open **既知語の取り込み** to preview the import. The preview gives separate counts for new words and words already marked known. Previewing alone does not change anything.
3. Choose **Import**, or **Cancel** to leave your known words alone. If every match is already known, the preview just offers **Close**.

Hikoboshi matches spelling and reading together. A known mark can hide furigana on matching labels and examples in supported views. The import does not add entries to Saved Words, change furigana in pasted Reader text, remove existing known marks, or change your Renshuu account. If the preview cannot complete, no partial list is offered.

The API key is stored on this device and used to authenticate requests to Renshuu. It is not included in exported launcher backups. You can remove it under **Renshuu連携**.
