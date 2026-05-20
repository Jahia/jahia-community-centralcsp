import {registry} from '@jahia/ui-extender';
import i18next from 'i18next';
import register from './CentralCsp/register';

export default function () {
    registry.add('callback', 'centralcsp', {
        targets: ['jahiaApp-init:50'],
        callback: async () => {
            await i18next.loadNamespaces('centralcsp', () => {
                console.debug('%c centralcsp: i18n namespace loaded', 'color: #463CBA');
            });
            register();
            console.debug('%c centralcsp: activation completed', 'color: #463CBA');
        }
    });
}
