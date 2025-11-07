import React from "react";
import { Button, message, Popconfirm } from "antd";
import { DeleteOutlined } from "@ant-design/icons";
import axios from "axios";

type DeleteSprintButtonProps = {
  sprintId: number | null;
  onDeleteSuccess?: () => void; // Callback function for refresh and other operations after successful deletion
};

export const DeleteSprintButton: React.FC<DeleteSprintButtonProps> = ({
  sprintId,
  onDeleteSuccess,
}) => {
  const handleDelete = async () => {
    try {
      await axios.delete(`/api/sprints/${sprintId}`, {
        headers: {
          Authorization: `Bearer ${localStorage.getItem("token")}`,
        },
      });
      message.success("Sprint deleted successfully!");
      onDeleteSuccess?.(); // Call callback function
    } catch (error) {
      console.error("Error deleting sprint:", error);
      message.error("Failed to delete sprint.");
    }
  };

  return (
    <Popconfirm
      title="Are you sure you want to delete this sprint?"
      onConfirm={handleDelete}
      okText="Yes"
      cancelText="No"
    >
      <Button
        type="primary"
        size="small"
        danger
        icon={<DeleteOutlined />}
      >
        {/* Delete */}
      </Button>
    </Popconfirm>
  );
};
