package net.resourcefolders.ui;

import net.mcreator.ui.dialogs.SearchUsagesDialog;
import net.mcreator.ui.init.L10N;
import net.mcreator.ui.init.UIRES;
import net.mcreator.ui.variants.modmaker.ModMaker;
import net.mcreator.workspace.elements.ModElement;
import net.mcreator.workspace.elements.TagElement;
import net.mcreator.workspace.elements.VariableElement;
import net.mcreator.minecraft.TagType;
import net.mcreator.workspace.references.ReferencesFinder;
import net.resourcefolders.folders.ResourceFolder;
import net.resourcefolders.folders.ResourceFolderData;
import net.resourcefolders.folders.ResourceFolderManager;
import net.resourcefolders.resources.deletion.ResourceFolderContentDeleter;
import net.resourcefolders.resources.ResourceFolderUsageFinder;
import net.resourcefolders.resources.ResourceSection;
import net.resourcefolders.resources.ResourceKey;
import net.resourcefolders.ui.dnd.ResourceFolderTransferHandler;
import org.apache.commons.text.StringEscapeUtils;

import javax.swing.*;
import java.awt.*;
import java.awt.event.KeyAdapter;
import java.awt.event.KeyEvent;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.function.Consumer;

public final class ResourceFolderPanel
        extends JPanel
{
    private static final int FOLDER_CELL_WIDTH = 150;
    private static final int FOLDER_CELL_HEIGHT = 44;
    private static final int MINIMUM_SCROLL_PANE_HEIGHT = 56;
    private static final int SCROLL_PANE_VERTICAL_PADDING = 12;
    private static final int MINIMUM_RESOURCE_AREA_HEIGHT = 120;

    private final ModMaker mcreator;
    private final ResourceFolderManager folderManager;
    private final ResourceSection section;

    private final DefaultListModel<ResourceFolder>
            folderListModel =
            new DefaultListModel<>();

    private final JList<ResourceFolder> folderList =
            new JList<>(folderListModel);

    private final JScrollPane folderScrollPane =
            new JScrollPane(folderList);

    private final ResourceFolderBreadcrumb breadcrumb;

    private final JButton upFolderButton =
            new JButton(
                    UIRES.get("laf.upFolder")
            );

    private final JButton renameFolderButton =
            new JButton(
                    UIRES.get("laf.renameFolder")
            );

    private final JButton deleteFolderButton =
            new JButton(
                    UIRES.get("16px.delete")
            );

    private final List<Consumer<String>>
            folderChangedListeners =
            new ArrayList<>();

    private final List<Runnable>
            resourcesChangedListeners =
            new ArrayList<>();

    private Runnable beforeContentsChange = () -> {};

    private String currentFolderId =
            ResourceFolderData.ROOT_ID;

    public ResourceFolderPanel(
            ModMaker mcreator,
            ResourceFolderManager folderManager,
            ResourceSection section)
    {
        super(new BorderLayout());
        this.mcreator = mcreator;
        this.folderManager = folderManager;
        this.section = section;

        breadcrumb =
                new ResourceFolderBreadcrumb(
                        folderManager,
                        section,
                        this::switchFolder
                );

        setOpaque(false);

        initializeToolbar();
        initializeFolderList();

        refresh();
    }

    public String getCurrentFolderId()
    {
        return currentFolderId;
    }

    @Override
    public Dimension getPreferredSize()
    {
        var preferredSize =
                super.getPreferredSize();

        int availableWidth =
                getWidth();

        if (availableWidth <= 0
                && getParent() != null)
        {
            availableWidth =
                    getParent().getWidth();
        }

        if (availableWidth <= 0)
        {
            return preferredSize;
        }

        var scrollPaneInsets =
                folderScrollPane.getInsets();

        int listWidth =
                Math.max(
                        FOLDER_CELL_WIDTH,
                        availableWidth
                                - scrollPaneInsets.left
                                - scrollPaneInsets.right
                );

        int columns =
                Math.max(
                        1,
                        listWidth / FOLDER_CELL_WIDTH
                );

        int rows =
                Math.max(
                        1,
                        (folderListModel.size()
                                + columns - 1)
                                / columns
                );

        int desiredScrollPaneHeight =
                rows * FOLDER_CELL_HEIGHT
                        + SCROLL_PANE_VERTICAL_PADDING;

        int nonListHeight =
                preferredSize.height
                        - folderScrollPane
                        .getPreferredSize()
                        .height;

        int maximumScrollPaneHeight =
                desiredScrollPaneHeight;

        var rootPane =
                getRootPane();

        if (rootPane != null
                && rootPane.getHeight() > 0)
        {
            var panelLocation =
                    SwingUtilities.convertPoint(
                            this,
                            0,
                            0,
                            rootPane
                    );

            maximumScrollPaneHeight =
                    rootPane.getHeight()
                            - panelLocation.y
                            - nonListHeight
                            - MINIMUM_RESOURCE_AREA_HEIGHT;
        }

        int scrollPaneHeight =
                Math.max(
                        MINIMUM_SCROLL_PANE_HEIGHT,
                        Math.min(
                                desiredScrollPaneHeight,
                                maximumScrollPaneHeight
                        )
                );

        return new Dimension(
                preferredSize.width,
                nonListHeight + scrollPaneHeight
        );
    }

    public void addFolderChangedListener(
            Consumer<String> listener)
    {
        folderChangedListeners.add(
                listener
        );
    }

    public void addResourcesChangedListener(
            Runnable listener)
    {
        resourcesChangedListeners.add(
                listener
        );
    }

    public void setBeforeContentsChange(Runnable listener)
    {
        beforeContentsChange = listener;
    }

    public void installAssetDropTarget(
            Runnable reloadSection)
    {
        folderList.setDropMode(
                DropMode.ON
        );

        folderList.setTransferHandler(
                new ResourceFolderTransferHandler(
                        folderManager,
                        section,
                        reloadSection
                )
        );

        breadcrumb.installAssetDropTarget(
                reloadSection
        );
    }

    private void initializeToolbar()
    {
        var toolbar =
                new JToolBar();

        toolbar.setFloatable(false);
        toolbar.setOpaque(false);

        toolbar.setBorder(
                BorderFactory.createEmptyBorder(
                        3,
                        5,
                        3,
                        5
                )
        );

        var addFolderButton =
                new JButton(
                        UIRES.get("laf.newFolder")
                );

        configureToolbarButton(
                addFolderButton
        );

        configureToolbarButton(
                upFolderButton
        );

        configureToolbarButton(
                renameFolderButton
        );

        configureToolbarButton(
                deleteFolderButton
        );

        addFolderButton.setToolTipText(
                section == ResourceSection.TAGS ? "Create tag folder"
                        : section == ResourceSection.VARIABLES ? "Create variable folder"
                        : "Create resource folder"
        );

        upFolderButton.setToolTipText(
                "Go to parent folder"
        );

        renameFolderButton.setToolTipText(
                "Rename selected folder"
        );

        deleteFolderButton.setToolTipText(
                "Delete selected folder and all its contents"
        );

        addFolderButton.addActionListener(_ ->
                createFolder()
        );

        upFolderButton.addActionListener(_ ->
                goToParentFolder()
        );

        renameFolderButton.addActionListener(_ ->
                renameSelectedFolder()
        );

        deleteFolderButton.addActionListener(_ ->
                deleteSelectedFolder()
        );

        toolbar.add(
                addFolderButton
        );

        toolbar.add(
                upFolderButton
        );

        toolbar.addSeparator();

        toolbar.add(
                renameFolderButton
        );

        toolbar.add(
                deleteFolderButton
        );

        toolbar.addSeparator();

        toolbar.add(
                breadcrumb
        );

        add(
                toolbar,
                BorderLayout.NORTH
        );
    }

    private void initializeFolderList()
    {
        folderList.setOpaque(false);

        folderList.setLayoutOrientation(
                JList.HORIZONTAL_WRAP
        );

        folderList.setVisibleRowCount(0);

        folderList.setFixedCellWidth(
                FOLDER_CELL_WIDTH
        );

        folderList.setFixedCellHeight(
                FOLDER_CELL_HEIGHT
        );

        folderList.setSelectionMode(
                ListSelectionModel.SINGLE_SELECTION
        );

        folderList.setCellRenderer(
                new FolderRenderer()
        );

        folderList.addListSelectionListener(_ ->
                updateFolderActionButtons()
        );

        folderList.addMouseListener(
                new MouseAdapter()
                {
                    @Override
                    public void mouseClicked(
                            MouseEvent event)
                    {
                        if (event.getClickCount()
                                == 2)
                        {
                            openSelectedFolder();
                        }
                    }
                }
        );

        folderList.addKeyListener(
                new KeyAdapter()
                {
                    @Override
                    public void keyPressed(
                            KeyEvent event)
                    {
                        switch (event.getKeyCode())
                        {
                            case KeyEvent.VK_ENTER ->
                                    openSelectedFolder();

                            case KeyEvent.VK_BACK_SPACE ->
                                    goToParentFolder();

                            case KeyEvent.VK_F2 ->
                                    renameSelectedFolder();

                            case KeyEvent.VK_DELETE ->
                                    deleteSelectedFolder();
                        }
                    }
                }
        );

        folderScrollPane.setOpaque(false);

        folderScrollPane
                .getViewport()
                .setOpaque(false);

        folderScrollPane.setHorizontalScrollBarPolicy(
                ScrollPaneConstants
                        .HORIZONTAL_SCROLLBAR_NEVER
        );

        folderScrollPane.setVerticalScrollBarPolicy(
                ScrollPaneConstants
                        .VERTICAL_SCROLLBAR_AS_NEEDED
        );

        folderScrollPane.setBorder(
                BorderFactory.createEmptyBorder(
                        0,
                        5,
                        4,
                        5
                )
        );

        folderScrollPane.setPreferredSize(
                new Dimension(
                        0,
                        MINIMUM_SCROLL_PANE_HEIGHT
                )
        );

        add(
                folderScrollPane,
                BorderLayout.CENTER
        );
    }

    private void createFolder()
    {
        var name =
                JOptionPane.showInputDialog(
                        mcreator,
                        "Folder name:",
                        section == ResourceSection.TAGS ? "Create Tag Folder"
                                : section == ResourceSection.VARIABLES ? "Create Variable Folder"
                                : "Create Resource Folder",
                        JOptionPane.PLAIN_MESSAGE
                );

        if (name == null)
        {
            return;
        }

        name = name.trim();

        if (!validateFolderName(name))
        {
            return;
        }

        if (folderManager.folderExists(
                section.getId(),
                name,
                currentFolderId))
        {
            JOptionPane.showMessageDialog(
                    mcreator,
                    "A folder with this name already exists here.",
                    "Folder Already Exists",
                    JOptionPane.ERROR_MESSAGE
            );

            return;
        }

        var folder =
                folderManager.createFolder(
                        section.getId(),
                        name,
                        currentFolderId
                );

        refresh();

        selectFolder(
                folder.getId()
        );
    }

    private void renameSelectedFolder()
    {
        var folder =
                folderList.getSelectedValue();

        if (folder == null)
        {
            return;
        }

        var result =
                JOptionPane.showInputDialog(
                        mcreator,
                        "Folder name:",
                        section == ResourceSection.TAGS ? "Rename Tag Folder"
                                : section == ResourceSection.VARIABLES ? "Rename Variable Folder"
                                : "Rename Resource Folder",
                        JOptionPane.PLAIN_MESSAGE,
                        null,
                        null,
                        folder.getName()
                );

        if (!(result instanceof String name))
        {
            return;
        }

        name = name.trim();

        if (!validateFolderName(name))
        {
            return;
        }

        if (name.equals(
                folder.getName()))
        {
            return;
        }

        if (folderManager.folderExists(
                section.getId(),
                name,
                folder.getParentId(),
                folder.getId()))
        {
            JOptionPane.showMessageDialog(
                    mcreator,
                    "A folder with this name already exists here.",
                    "Folder Already Exists",
                    JOptionPane.ERROR_MESSAGE
            );

            return;
        }

        folderManager.renameFolder(
                section.getId(),
                folder.getId(),
                name
        );

        var folderId =
                folder.getId();

        refresh();

        selectFolder(
                folderId
        );
    }

    private void deleteSelectedFolder()
    {
        var folder =
                folderList.getSelectedValue();

        if (folder == null)
        {
            return;
        }

        beforeContentsChange.run();

        var folderTreeSize =
                folderManager.getFolderTreeSize(
                        section.getId(),
                        folder.getId()
                );

        var resourceKeys =
                folderManager
                        .getResourceKeysInFolderTree(
                                section.getId(),
                                folder.getId()
                        );

        int nestedFolderCount =
                Math.max(
                        0,
                        folderTreeSize - 1
                );

        if (section == ResourceSection.TAGS)
        {
            deleteTagFolder(folder, resourceKeys, nestedFolderCount);
            return;
        }

        if (section == ResourceSection.VARIABLES)
        {
            deleteVariableFolder(folder, resourceKeys, nestedFolderCount);
            return;
        }

        if (!confirmFolderDeletion(
                folder,
                resourceKeys,
                nestedFolderCount))
        {
            return;
        }

        var deletionResult =
                ResourceFolderContentDeleter
                        .deleteResources(
                                mcreator,
                                section,
                                resourceKeys
                        );

        if (!deletionResult.successful())
        {
            showDeletionMessages(
                    "Resource Deletion Failed",
                    "The folder was not deleted and its metadata was preserved. Resources moved before the failure were restored when possible.",
                    deletionResult.messages(),
                    JOptionPane.ERROR_MESSAGE
            );

            notifyResourcesChanged();

            return;
        }

        folderManager.deleteFolderTree(
                section.getId(),
                folder.getId()
        );

        refresh();

        notifyResourcesChanged();

        if (!deletionResult.messages().isEmpty())
        {
            showDeletionMessages(
                    "Resource Cleanup Warning",
                    "The resources and folder were removed, but some temporary staged data could not be deleted.",
                    deletionResult.messages(),
                    JOptionPane.WARNING_MESSAGE
            );
        }
    }

    private void deleteTagFolder(ResourceFolder folder, Set<String> tagKeys, int nestedFolderCount)
    {
        var workspace = mcreator.getWorkspace();
        var tags = new ArrayList<TagElement>();

        for (var tag : workspace.getTagElements().keySet())
        {
            if (tagKeys.contains(ResourceKey.of(tag, workspace)))
            {
                tags.add(tag);
            }
        }

        for (var tag : tags)
        {
            if (tag.type() == TagType.PAINTING_VARIANTS
                    || tag.type() == TagType.BANNER_PATTERNS
                    || tag.type() == TagType.POINTS_OF_INTEREST
                    || workspace.getTagElements().get(tag).stream().anyMatch(TagElement.Entry::isManaged))
            {
                JOptionPane.showMessageDialog(mcreator,
                        "This folder contains a read-only or managed tag. Remove those tags from the folder before deleting it.",
                        "Cannot Delete Tag Folder", JOptionPane.ERROR_MESSAGE);
                return;
            }
        }

        var message = "Delete folder \"" + folder.getName() + "\" and its "
                + nestedFolderCount + " subfolder(s) and " + tags.size()
                + " tag(s)? This also deletes the tags from the workspace and cannot be undone.";

        if (JOptionPane.showConfirmDialog(mcreator, message, "Delete Tag Folder",
                JOptionPane.YES_NO_OPTION, JOptionPane.WARNING_MESSAGE) != JOptionPane.YES_OPTION)
        {
            return;
        }

        for (var tag : tags)
        {
            workspace.removeTagElement(tag);
        }

        folderManager.deleteFolderTree(section.getId(), folder.getId());
        refresh();
        notifyResourcesChanged();
    }

    private void deleteVariableFolder(ResourceFolder folder, Set<String> variableKeys,
            int nestedFolderCount)
    {
        var workspace = mcreator.getWorkspace();
        var variables = new ArrayList<VariableElement>();
        for (var variable : workspace.getVariableElements())
        {
            if (variableKeys.contains(ResourceKey.of(variable, workspace)))
            {
                variables.add(variable);
            }
        }

        var references = new HashSet<ModElement>();
        mcreator.setCursor(Cursor.getPredefinedCursor(Cursor.WAIT_CURSOR));
        try
        {
            for (var variable : variables)
            {
                references.addAll(ReferencesFinder.searchGlobalVariableUsages(
                        workspace, List.of(variable.getName())));
            }
        }
        finally
        {
            mcreator.setCursor(Cursor.getDefaultCursor());
        }

        var message = "Folder &quot;" + StringEscapeUtils.escapeHtml3(folder.getName())
                + "&quot; contains " + variables.size() + " variable(s) and "
                + nestedFolderCount + " subfolder(s).<br>Deleting it also deletes those variables "
                + "from the workspace. This action cannot be undone.";
        if (!SearchUsagesDialog.showDeleteDialog(mcreator,
                L10N.t("dialog.search_usages.type.global_variable"), references, message))
        {
            return;
        }

        for (var variable : variables)
        {
            workspace.removeVariableElement(variable);
        }
        folderManager.deleteFolderTree(section.getId(), folder.getId());
        refresh();
        notifyResourcesChanged();
    }

    private void showDeletionMessages(
            String title,
            String summary,
            List<String> messages,
            int messageType)
    {
        var details =
                new StringBuilder(
                        summary
                );

        int displayedMessages =
                Math.min(
                        messages.size(),
                        10
                );

        for (int i = 0;
             i < displayedMessages;
             i++)
        {
            details
                    .append("\n\n- ")
                    .append(messages.get(i));
        }

        if (messages.size() > displayedMessages)
        {
            details
                    .append("\n\n... and ")
                    .append(
                            messages.size()
                                    - displayedMessages
                    )
                    .append(" more issue(s).");
        }

        JOptionPane.showMessageDialog(
                mcreator,
                details.toString(),
                title,
                messageType
        );
    }

    private boolean confirmFolderDeletion(
            ResourceFolder folder,
            Set<String> resourceKeys,
            int nestedFolderCount)
    {
        mcreator.setCursor(
                Cursor.getPredefinedCursor(
                        Cursor.WAIT_CURSOR
                )
        );

        final Set<ModElement> references;

        try
        {
            references =
                    ResourceFolderUsageFinder.findUsages(
                            mcreator,
                            section,
                            resourceKeys
                    );
        }
        finally
        {
            mcreator.setCursor(
                    Cursor.getDefaultCursor()
            );
        }

        var messageSuffix =
                "Folder &quot;"
                        + StringEscapeUtils.escapeHtml3(folder.getName())
                        + "&quot; contains "
                        + resourceKeys.size()
                        + " resource(s) and "
                        + nestedFolderCount
                        + " subfolder(s).<br>"
                        + "The folder structure will also be deleted. "
                        + "This action cannot be undone.";

        return SearchUsagesDialog.showDeleteDialog(
                mcreator,
                getResourceUsageType(),
                references,
                messageSuffix
        );
    }

    private String getResourceUsageType()
    {
        return switch (section)
        {
            case TEXTURES ->
                    L10N.t(
                            "dialog.search_usages.type.resource.texture"
                    );

            case MODELS ->
                    L10N.t(
                            "dialog.search_usages.type.resource.model"
                    );

            case ANIMATIONS ->
                    L10N.t(
                            "dialog.search_usages.type.resource.animation"
                    );

            case SOUNDS ->
                    L10N.t(
                            "dialog.search_usages.type.resource.sound"
                    );

            case STRUCTURES ->
                    L10N.t(
                            "dialog.search_usages.type.resource.structure"
                    );

            case SCREENSHOTS ->
                    "screenshot";

            case TAGS -> "tag";

            case VARIABLES -> L10N.t("dialog.search_usages.type.global_variable");
        };
    }

    private boolean validateFolderName(
            String name)
    {
        if (name.isEmpty())
        {
            return false;
        }

        if (!name.matches(
                "[A-Za-z0-9._ -]+"))
        {
            JOptionPane.showMessageDialog(
                    mcreator,
                    "Folder names can only contain letters, numbers, spaces, '.', '_' and '-'.",
                    "Invalid Folder Name",
                    JOptionPane.ERROR_MESSAGE
            );

            return false;
        }

        return true;
    }

    private void openSelectedFolder()
    {
        var folder =
                folderList.getSelectedValue();

        if (folder == null)
        {
            return;
        }

        switchFolder(
                folder.getId()
        );
    }

    private void goToParentFolder()
    {
        if (ResourceFolderData.ROOT_ID.equals(
                currentFolderId))
        {
            return;
        }

        switchFolder(
                folderManager.getParentId(
                        section.getId(),
                        currentFolderId
                )
        );
    }

    private void switchFolder(
            String folderId)
    {
        if (folderId == null)
        {
            folderId =
                    ResourceFolderData.ROOT_ID;
        }

        if (!ResourceFolderData.ROOT_ID.equals(
                folderId)
                && folderManager.getFolder(
                section.getId(),
                folderId
        ) == null)
        {
            folderId =
                    ResourceFolderData.ROOT_ID;
        }

        currentFolderId =
                folderId;

        refresh();

        notifyFolderChanged();
    }

    private void notifyFolderChanged()
    {
        for (var listener :
                folderChangedListeners)
        {
            listener.accept(
                    currentFolderId
            );
        }
    }

    private void notifyResourcesChanged()
    {
        for (var listener :
                resourcesChangedListeners)
        {
            listener.run();
        }
    }

    private void refresh()
    {
        folderListModel.clear();

        for (var folder :
                folderManager.getChildren(
                        section.getId(),
                        currentFolderId))
        {
            folderListModel.addElement(
                    folder
            );
        }

        breadcrumb.reloadPath(
                currentFolderId
        );

        upFolderButton.setEnabled(
                !ResourceFolderData.ROOT_ID.equals(
                        currentFolderId
                )
        );

        updateFolderActionButtons();

        revalidate();
        repaint();
    }

    private void selectFolder(
            String folderId)
    {
        for (int i = 0;
             i < folderListModel.size();
             i++)
        {
            var folder =
                    folderListModel.get(i);

            if (folder
                    .getId()
                    .equals(folderId))
            {
                folderList.setSelectedIndex(
                        i
                );

                folderList.ensureIndexIsVisible(
                        i
                );

                return;
            }
        }
    }

    private void updateFolderActionButtons()
    {
        boolean folderSelected =
                folderList.getSelectedValue()
                        != null;

        renameFolderButton.setEnabled(
                folderSelected
        );

        deleteFolderButton.setEnabled(
                folderSelected
        );
    }

    private static void configureToolbarButton(
            JButton button)
    {
        button.setContentAreaFilled(false);

        button.setBorderPainted(false);

        button.setBorder(
                BorderFactory.createEmptyBorder(
                        0,
                        3,
                        0,
                        3
                )
        );

        button.setCursor(
                Cursor.getPredefinedCursor(
                        Cursor.HAND_CURSOR
                )
        );
    }

    private static final class FolderRenderer
            extends DefaultListCellRenderer
    {
        private final Icon folderIcon =
                UIManager.getIcon(
                        "FileView.directoryIcon"
                );

        @Override
        public Component
        getListCellRendererComponent(
                JList<?> list,
                Object value,
                int index,
                boolean isSelected,
                boolean cellHasFocus)
        {
            var dropLocation =
                    list.getDropLocation();

            boolean isDropTarget =
                    dropLocation != null
                            && !dropLocation.isInsert()
                            && dropLocation.getIndex()
                            == index;

            super.getListCellRendererComponent(
                    list,
                    value,
                    index,
                    isSelected || isDropTarget,
                    cellHasFocus
            );

            if (value
                    instanceof ResourceFolder folder)
            {
                setText(
                        folder.getName()
                );

                setIcon(
                        folderIcon
                );
            }

            setBorder(
                    BorderFactory.createEmptyBorder(
                            4,
                            8,
                            4,
                            8
                    )
            );

            return this;
        }
    }
}
